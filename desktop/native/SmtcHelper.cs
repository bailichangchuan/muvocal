// MuVocal Windows 系统媒体控制（SMTC）辅助进程：C# 5 / .NET Framework 4.x，由 Gradle 用系统自带 csc.exe 编译。
// 用法：SmtcHelper.exe <hostPid>；stdin 接收 "STATE|status|title|artist|album|posMs|durMs" 与 "QUIT"，
// stdout 输出 "READY"、"ERROR|msg"、"BTN|PLAY|PAUSE|STOP|NEXT|PREV"、"SEEK|<ms>"。
using System;
using System.Globalization;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Runtime.InteropServices.WindowsRuntime;
using System.Text;
using System.Threading;
using Windows.Foundation;
using Windows.Media;
using Windows.Media.Playback;

namespace MuVocalSmtc
{
    [ComImport]
    [Guid("ddb0472d-c911-4a1f-86d9-dc3d71a95f5a")]
    [InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    internal interface ISystemMediaTransportControlsInterop
    {
        // IInspectable 基接口的 3 个方法（vtable 位于 IUnknown 之后、接口方法之前）
        [PreserveSig]
        int GetIids(out uint iidCount, out IntPtr iids);

        [PreserveSig]
        int GetRuntimeClassName(out IntPtr className);

        [PreserveSig]
        int GetTrustLevel(out int trustLevel);

        [PreserveSig]
        int GetForWindow(IntPtr appWindow, ref Guid riid, [MarshalAs(UnmanagedType.IUnknown)] out object mediaTransportControls);
    }

    internal static class Program
    {
        private static readonly object OutLock = new object();
        private static SystemMediaTransportControls _smtc;

        [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        private static extern IntPtr CreateWindowExW(
            int exStyle, string className, string windowName, int style,
            int x, int y, int width, int height,
            IntPtr parent, IntPtr menu, IntPtr instance, IntPtr param);

        [DllImport("combase.dll")]
        private static extern int RoInitialize(int initType);

        private static void Emit(string line)
        {
            lock (OutLock)
            {
                Console.Out.WriteLine(line);
                Console.Out.Flush();
            }
        }

        // SMTC 要求 HWND 属于调用进程，辅助进程自建一个不可见顶层窗口即可。
        private static IntPtr CreateHostWindow()
        {
            return CreateWindowExW(0, "STATIC", "MuVocalSmtcHost", 0, 0, 0, 0, 0,
                IntPtr.Zero, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero);
        }

        private static string Unescape(string s)
        {
            if (string.IsNullOrEmpty(s)) return "";
            return s.Replace("%7C", "|").Replace("%25", "%");
        }

        private static string Escape(string s)
        {
            if (string.IsNullOrEmpty(s)) return "";
            return s.Replace("%", "%25").Replace("|", "%7C").Replace("\r", " ").Replace("\n", " ");
        }

        private static int Main(string[] args)
        {
            try
            {
                Console.OutputEncoding = new UTF8Encoding(false);
                Console.InputEncoding = new UTF8Encoding(false);
            }
            catch
            {
            }
            // 兼容可选参数：<hostPid>（保留但不再需要，SMTC 绑定到辅助进程自身窗口）
            try { RoInitialize(1); } catch { }

            IntPtr hwnd = CreateHostWindow();
            if (hwnd == IntPtr.Zero)
            {
                Emit("ERROR|create host window failed");
                return 3;
            }
            try
            {
                object factoryObj = WindowsRuntimeMarshal.GetActivationFactory(typeof(SystemMediaTransportControls));
                ISystemMediaTransportControlsInterop factory = (ISystemMediaTransportControlsInterop)factoryObj;
                // ISystemMediaTransportControls 默认接口 IID（typeof(SystemMediaTransportControls).GUID 在 csc WinMD 投影下并非该接口）
                Guid iid = new Guid("99fa3ff4-1742-42a6-902e-087d41f965ec");
                object smtcObj;
                int hr = factory.GetForWindow(hwnd, ref iid, out smtcObj);
                if (hr != 0 || smtcObj == null)
                {
                    Emit("ERROR|GetForWindow hr=0x" + hr.ToString("X8"));
                    return 4;
                }
                _smtc = (SystemMediaTransportControls)smtcObj;
            }
            catch (Exception ex)
            {
                Emit("ERROR|smtc init " + ex.GetType().Name + ": " + ex.Message);
                return 4;
            }
            try
            {
                _smtc.IsEnabled = true;
                // csc 4.x 对 WinRT 事件投影支持不完整，改为反射调用 add_ 访问器
                MethodInfo addBtn = typeof(SystemMediaTransportControls).GetMethod("add_ButtonPressed",
                    BindingFlags.Public | BindingFlags.Instance);
                MethodInfo addSeek = typeof(SystemMediaTransportControls).GetMethod("add_PlaybackPositionChangeRequested",
                    BindingFlags.Public | BindingFlags.Instance);
                if (addBtn != null)
                {
                    addBtn.Invoke(_smtc, new object[] {
                        new TypedEventHandler<SystemMediaTransportControls, SystemMediaTransportControlsButtonPressedEventArgs>(OnButtonPressed)
                    });
                }
                if (addSeek != null)
                {
                    addSeek.Invoke(_smtc, new object[] {
                        new TypedEventHandler<SystemMediaTransportControls, PlaybackPositionChangeRequestedEventArgs>(OnSeekRequested)
                    });
                }
            }
            catch (Exception ex)
            {
                Emit("ERROR|smtc enable " + ex.GetType().Name + ": " + ex.Message);
                return 5;
            }
            Emit("READY");

            try
            {
                string line;
                while ((line = Console.In.ReadLine()) != null)
                {
                    if (line.Length == 0) continue;
                    if (line == "QUIT") break;
                    try
                    {
                        Handle(line);
                    }
                    catch (Exception ex)
                    {
                        Emit("ERROR|handle " + ex.GetType().Name + ": " + ex.Message);
                    }
                }
            }
            catch
            {
            }
            try { _smtc.IsEnabled = false; } catch { }
            return 0;
        }

        private static void Handle(string line)
        {
            string[] parts = line.Split('|');
            if (parts.Length < 7 || parts[0] != "STATE") return;
            string status = parts[1];
            string title = Unescape(parts[2]);
            string artist = Unescape(parts[3]);
            string album = Unescape(parts[4]);
            double pos = 0, dur = 0;
            double.TryParse(parts[5], NumberStyles.Any, CultureInfo.InvariantCulture, out pos);
            double.TryParse(parts[6], NumberStyles.Any, CultureInfo.InvariantCulture, out dur);
            Update(status, title, artist, album, pos, dur);
        }

        private static void Update(string status, string title, string artist, string album, double posMs, double durMs)
        {
            if (status == "playing") _smtc.PlaybackStatus = MediaPlaybackStatus.Playing;
            else if (status == "paused") _smtc.PlaybackStatus = MediaPlaybackStatus.Paused;
            else _smtc.PlaybackStatus = MediaPlaybackStatus.Stopped;

            _smtc.IsPlayEnabled = true;
            _smtc.IsPauseEnabled = true;
            _smtc.IsNextEnabled = true;
            _smtc.IsPreviousEnabled = true;
            _smtc.IsStopEnabled = true;
            _smtc.IsFastForwardEnabled = false;
            _smtc.IsRewindEnabled = false;

            SystemMediaTransportControlsDisplayUpdater updater = _smtc.DisplayUpdater;
            updater.Type = MediaPlaybackType.Music;
            updater.MusicProperties.Title = title ?? "";
            updater.MusicProperties.Artist = artist ?? "";
            updater.MusicProperties.AlbumTitle = album ?? "";
            updater.Update();

            SystemMediaTransportControlsTimelineProperties tl = new SystemMediaTransportControlsTimelineProperties();
            double safeDur = Math.Max(0, durMs);
            double safePos = Math.Max(0, posMs);
            if (safeDur > 0 && safePos > safeDur) safePos = safeDur;
            tl.StartTime = TimeSpan.Zero;
            tl.MinSeekTime = TimeSpan.Zero;
            tl.EndTime = TimeSpan.FromMilliseconds(safeDur);
            tl.MaxSeekTime = TimeSpan.FromMilliseconds(safeDur);
            tl.Position = TimeSpan.FromMilliseconds(safePos);
            _smtc.UpdateTimelineProperties(tl);
        }

        private static void OnButtonPressed(SystemMediaTransportControls sender, SystemMediaTransportControlsButtonPressedEventArgs args)
        {
            string name;
            switch (args.Button)
            {
                case SystemMediaTransportControlsButton.Play: name = "PLAY"; break;
                case SystemMediaTransportControlsButton.Pause: name = "PAUSE"; break;
                case SystemMediaTransportControlsButton.Stop: name = "STOP"; break;
                case SystemMediaTransportControlsButton.Next: name = "NEXT"; break;
                case SystemMediaTransportControlsButton.Previous: name = "PREV"; break;
                case SystemMediaTransportControlsButton.FastForward: name = "FF"; break;
                case SystemMediaTransportControlsButton.Rewind: name = "RW"; break;
                default: name = args.Button.ToString().ToUpperInvariant(); break;
            }
            Emit("BTN|" + name);
        }

        private static void OnSeekRequested(SystemMediaTransportControls sender, PlaybackPositionChangeRequestedEventArgs args)
        {
            long ms = (long)args.RequestedPlaybackPosition.TotalMilliseconds;
            Emit("SEEK|" + ms.ToString(CultureInfo.InvariantCulture));
        }
    }
}
