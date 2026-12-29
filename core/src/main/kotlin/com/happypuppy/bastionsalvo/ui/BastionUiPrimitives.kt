package com.happypuppy.bastionsalvo.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer

/**
 * Shared Toy-Box Brass & Timber slate-navy libGDX colors derived directly from [BastionPaletteHex].
 */
object BastionUiPalette {
    val SKY_TOP: Color = rgb(BastionPaletteHex.SKY_TOP)
    val HUD_BG: Color = rgb(BastionPaletteHex.HUD_BG, 0.96f)
    val HUD_BG_SOLID: Color = rgb(BastionPaletteHex.HUD_BG)
    val HUD_ELEVATED: Color = rgb(BastionPaletteHex.HUD_ELEVATED)
    val HUD_PRESSED: Color = rgb(BastionPaletteHex.HUD_PRESSED)
    val CARD_BG: Color = rgb(BastionPaletteHex.CARD_BG, 0.98f)
    val CARD_ROW: Color = rgb(BastionPaletteHex.CARD_ROW)
    val BORDER_BRASS: Color = rgb(BastionPaletteHex.BORDER_BRASS)
    val BORDER_SUBTLE: Color = rgb(BastionPaletteHex.BORDER_SUBTLE)
    val SCRIM_MODAL: Color = Color(0.04f, 0.06f, 0.12f, 0.68f)

    val TEXT_PRIMARY: Color = rgb(BastionPaletteHex.TEXT_PRIMARY)
    val TEXT_SECONDARY: Color = rgb(BastionPaletteHex.TEXT_SECONDARY)
    val TEXT_MUTED: Color = rgb(BastionPaletteHex.TEXT_MUTED)
    val TEXT_ON_BRASS: Color = rgb(BastionPaletteHex.TEXT_ON_BRASS)
    val TEXT_ON_LIGHT: Color = rgb(BastionPaletteHex.TEXT_ON_LIGHT)

    val PILL_CREAM: Color = rgb(BastionPaletteHex.PILL_CREAM)
    val PILL_CREAM_BORDER: Color = rgb(BastionPaletteHex.PILL_CREAM_BORDER)
    val PILL_CREAM_DIM: Color = Color(0.76f, 0.74f, 0.68f, 1f)

    val ACCENT_PRIMARY: Color = rgb(BastionPaletteHex.ACCENT_PRIMARY)
    val ACCENT_AMBER: Color = rgb(BastionPaletteHex.ACCENT_AMBER)
    val ACCENT_SUCCESS: Color = rgb(BastionPaletteHex.ACCENT_SUCCESS)
    val ACCENT_DANGER: Color = rgb(BastionPaletteHex.ACCENT_DANGER)

    val ACTION_PRIMARY_BG: Color = rgb(BastionPaletteHex.ACTION_PRIMARY_BG)
    val ACTION_SECONDARY_BG: Color = rgb(BastionPaletteHex.ACTION_SECONDARY_BG)
    val ACTION_DANGER_BG: Color = rgb(BastionPaletteHex.ACTION_DANGER_BG)
    val ACTION_SUCCESS_BG: Color = rgb(BastionPaletteHex.ACTION_SUCCESS_BG)

    val PLAYER_BLUE: Color = rgb(com.happypuppy.bastionsalvo.sim.Tuning.PLAYER_FACTION_HEX)
    val RIVAL_RED: Color = rgb(com.happypuppy.bastionsalvo.sim.Tuning.RIVAL_FACTION_HEX)
    val TIMBER: Color = rgb(com.happypuppy.bastionsalvo.sim.Tuning.TIMBER_BEAM_HEX)
    val INK: Color = rgb(com.happypuppy.bastionsalvo.sim.Tuning.INK_OUTLINE_HEX)

    fun rgb(hex: Int, alpha: Float = 1f): Color = Color(
        ((hex shr 16) and 0xFF) / 255f,
        ((hex shr 8) and 0xFF) / 255f,
        (hex and 0xFF) / 255f,
        alpha,
    )
}

object BastionUiPrimitives {
    fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    fun drawRoundedRectFilled(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Color,
    ) {
        if (w <= 0f || h <= 0f) return
        val r = radius.coerceAtMost(minOf(w, h) * 0.5f)
        shapes.color = color
        shapes.rect(x + r, y, w - 2f * r, h)
        shapes.rect(x, y + r, r, h - 2f * r)
        shapes.rect(x + w - r, y + r, r, h - 2f * r)
        if (r > 0.5f) {
            shapes.arc(x + r, y + r, r, 180f, 90f, 6)
            shapes.arc(x + w - r, y + r, r, 270f, 90f, 6)
            shapes.arc(x + r, y + h - r, r, 90f, 90f, 6)
            shapes.arc(x + w - r, y + h - r, r, 0f, 90f, 6)
        }
    }

    fun drawBorderedRect(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        fill: Color,
        border: Color,
        borderWidth: Float = 2f,
    ) {
        drawRoundedRectFilled(
            shapes,
            x - borderWidth,
            y - borderWidth,
            w + borderWidth * 2f,
            h + borderWidth * 2f,
            radius + borderWidth,
            border,
        )
        drawRoundedRectFilled(shapes, x, y, w, h, radius, fill)
    }

    fun drawButton(
        shapes: ShapeRenderer,
        rect: HitRect,
        fill: Color,
        border: Color = BastionUiPalette.BORDER_SUBTLE,
        radius: Float = 10f,
        borderWidth: Float = 2f,
    ) {
        drawBorderedRect(shapes, rect.x, rect.y, rect.w, rect.h, radius, fill, border, borderWidth)
    }

    fun drawModalCard(
        shapes: ShapeRenderer,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        card: HitRect,
        accentBorder: Color = BastionUiPalette.BORDER_BRASS,
    ) {
        shapes.color = BastionUiPalette.SCRIM_MODAL
        shapes.rect(leftX, bottomY, worldW, worldH)
        // Outer ink frame + brass rim + slate-navy card body
        drawRoundedRectFilled(shapes, card.x - 4f, card.y - 4f, card.w + 8f, card.h + 8f, 20f, BastionUiPalette.INK)
        drawRoundedRectFilled(shapes, card.x - 2f, card.y - 2f, card.w + 4f, card.h + 4f, 18f, accentBorder)
        drawRoundedRectFilled(shapes, card.x, card.y, card.w, card.h, 16f, BastionUiPalette.CARD_BG)
    }

    fun drawCenteredText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        centerX: Float,
        centerY: Float,
        scale: Float,
        color: Color = BastionUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(
            batch,
            layout,
            centerX - layout.width * 0.5f,
            centerY + layout.height * 0.5f + BastionTypography.opticalYOffset(scale),
        )
    }

    fun drawLeftText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        leftX: Float,
        centerY: Float,
        scale: Float,
        color: Color = BastionUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(
            batch,
            layout,
            leftX,
            centerY + layout.height * 0.5f + BastionTypography.opticalYOffset(scale),
        )
    }

    fun drawRightText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        rightX: Float,
        centerY: Float,
        scale: Float,
        color: Color = BastionUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(
            batch,
            layout,
            rightX - layout.width,
            centerY + layout.height * 0.5f + BastionTypography.opticalYOffset(scale),
        )
    }
}
