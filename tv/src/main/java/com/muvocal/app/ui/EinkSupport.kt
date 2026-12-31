package com.muvocal.app.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode

/** 当前是否处于墨水屏模式（高对比黑白、去动画/渐变/滚动动画）。 */
val LocalEinkMode = staticCompositionLocalOf { false }

/** 墨水屏模式下关闭点击水波纹，避免 e-ink 屏上产生残影与闪烁。 */
object NoIndication : IndicationNodeFactory {
    private class NoIndicationNode : Modifier.Node(), DrawModifierNode {
        override fun ContentDrawScope.draw() {
            drawContent()
        }
    }

    override fun create(interactionSource: InteractionSource): Modifier.Node = NoIndicationNode()

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 0
}
