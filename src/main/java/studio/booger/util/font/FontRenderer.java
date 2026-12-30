package studio.booger.util.font;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.systems.RenderSystem;
import studio.booger.Booger;
import studio.booger.util.render.batch.BatchRenderer;
import studio.booger.util.render.Layers;
import studio.booger.util.render.state.FontRunRenderState;
import static studio.booger.util.traits.Util.mc;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import org.joml.Matrix3x2f;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

public class FontRenderer implements AutoCloseable {
	private static final int ATLAS_SIZE = 1024;
	private static final int PADDING = 2;

	private final Font font;
	private final Font fallbackFont;
	private final String name;
	private final int physicalSize;
	private final BufferedImage image;
	private final Graphics2D graphics;
	private final FontMetrics metrics;
	private final FontMetrics fallbackMetrics;
	private final int renderHeight;
	private final NativeImage nativeImage;
	private final DynamicTexture texture;
	private final Identifier textureId;
	private final Map<Integer, Glyph> glyphs = new HashMap<>();

	private final Map<String, Layout> layouts = new LinkedHashMap<>(64, 0.75f, true);
	private int cachedCharacters;
	private static final int MAX_LAYOUTS = 512;
	private static final int MAX_CACHED_CHARACTERS = 16384;

	private static final Map<Character, Integer> COLOR_CODES = new HashMap<>();
	static {
		COLOR_CODES.put('0', 0x000000); COLOR_CODES.put('1', 0x0000AA);
		COLOR_CODES.put('2', 0x00AA00); COLOR_CODES.put('3', 0x00AAAA);
		COLOR_CODES.put('4', 0xAA0000); COLOR_CODES.put('5', 0xAA00AA);
		COLOR_CODES.put('6', 0xFFAA00); COLOR_CODES.put('7', 0xAAAAAA);
		COLOR_CODES.put('8', 0x555555); COLOR_CODES.put('9', 0x5555FF);
		COLOR_CODES.put('a', 0x55FF55); COLOR_CODES.put('b', 0x55FFFF);
		COLOR_CODES.put('c', 0xFF5555); COLOR_CODES.put('d', 0xFF55FF);
		COLOR_CODES.put('e', 0xFFFF55); COLOR_CODES.put('f', 0xFFFFFF);
	}

	private static boolean isFormatCode(char c) {
		c = Character.toLowerCase(c);
		return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'k' && c <= 'o') || c == 'r';
	}

	private int cursorX = PADDING;
	private int cursorY = PADDING;
	private int rowHeight;
	private boolean dirty;
	private int dirtyX0 = ATLAS_SIZE, dirtyY0 = ATLAS_SIZE, dirtyX1, dirtyY1;

	public FontRenderer(Font font, Font fallbackFont, String name, int physicalSize) {
		this.font = font.deriveFont(Font.PLAIN, (float) physicalSize);
		this.fallbackFont = (fallbackFont == null ? font : fallbackFont).deriveFont(Font.PLAIN, (float) physicalSize);
		this.name = name;
		this.physicalSize = physicalSize;
		this.image = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE, BufferedImage.TYPE_INT_ARGB);
		this.graphics = image.createGraphics();
		this.graphics.setColor(Color.WHITE);
		this.graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		this.graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		this.graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
		this.graphics.setFont(this.font);
		this.metrics = graphics.getFontMetrics(this.font);
		this.fallbackMetrics = graphics.getFontMetrics(this.fallbackFont);
		this.renderHeight = Math.max(metrics.getHeight(), fallbackMetrics.getHeight());
		this.rowHeight = renderHeight + PADDING * 2;
		this.nativeImage = new NativeImage(ATLAS_SIZE, ATLAS_SIZE, true);
		this.texture = new DynamicTexture(() -> "booger font " + name + " " + physicalSize, nativeImage);
		this.textureId = Identifier.fromNamespaceAndPath("booger", "font/runtime/" + name + "_" + physicalSize);
		mc.getTextureManager().register(textureId, texture);
		ensureGlyphs("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 .,:;!?/\\_-+[]()<>|");
		upload();
	}

	public void draw(GuiGraphics gui, String text, int x, int y, int color, boolean shadow) {
		if (text == null || text.isEmpty()) return;
		layout(text);
		if (dirty) upload();

		int baseArgb = color == 0 ? 0xFFFFFFFF : color;
		BatchRenderer batch = Booger.fontRenderManager == null ? null : Booger.fontRenderManager.batch();
		if (batch != null && batch.isActive()) {
			float guiScale = guiScale();
			if (shadow) {
				int shadowAlpha = Math.max(0x30, (int) (((baseArgb >>> 24) & 255) * 0.38f));
				emitBatch(batch, text, x + 0.6f, y + 0.7f, shadowAlpha << 24, true, guiScale, null);
			}
			emitBatch(batch, text, x, y, baseArgb, false, guiScale, null);
			return;
		}
		drawPreparedImmediately(gui, text, x, y, color, shadow);
	}

	public void drawImmediately(GuiGraphics gui, String text, int x, int y, int color, boolean shadow) {
		if (text == null || text.isEmpty()) return;
		layout(text);
		if (dirty) upload();
		drawPreparedImmediately(gui, text, x, y, color, shadow);
	}

	private void drawPreparedImmediately(GuiGraphics gui, String text, int x, int y, int color, boolean shadow) {
		int baseArgb = color == 0 ? 0xFFFFFFFF : color;
		float guiScale = guiScale();
		gui.pose().pushMatrix();
		gui.pose().scale(1.0f / guiScale);
		if (shadow) {
			int shadowAlpha = Math.max(0x30, (int) (((baseArgb >>> 24) & 255) * 0.38f));
			drawPhysical(gui, text, Math.round((x + 0.6f) * guiScale), Math.round((y + 0.7f) * guiScale), shadowAlpha << 24, true);
		}
		drawPhysical(gui, text, Math.round(x * guiScale), Math.round(y * guiScale), baseArgb, false);
		gui.pose().popMatrix();
	}

	public void drawGradient(GuiGraphics gui, String text, int x, int y, int leftColor, int rightColor, boolean shadow) {
		if (text == null || text.isEmpty()) return;
		layout(text);
		if (dirty) upload();

		float total = Math.max(1.0f, physicalWidth(text));
		Gradient gradient = new Gradient(leftColor, rightColor, total);
		BatchRenderer batch = Booger.fontRenderManager == null ? null : Booger.fontRenderManager.batch();
		if (batch != null && batch.isActive()) {
			float guiScale = guiScale();
			if (shadow) {
				int shadowAlpha = Math.max(0x30, (int) (((leftColor >>> 24) & 255) * 0.38f));
				emitBatch(batch, text, x + 0.6f, y + 0.7f, shadowAlpha << 24, true, guiScale, null);
			}
			emitBatch(batch, text, x, y, leftColor, false, guiScale, gradient);
			return;
		}
		float guiScale = guiScale();
		gui.pose().pushMatrix();
		gui.pose().scale(1.0f / guiScale);
		if (shadow) {
			int shadowAlpha = Math.max(0x30, (int) (((leftColor >>> 24) & 255) * 0.38f));
			drawPhysical(gui, text, Math.round((x + 0.6f) * guiScale), Math.round((y + 0.7f) * guiScale), shadowAlpha << 24, true);
		}
		int originX = Math.round(x * guiScale);
		int originY = Math.round(y * guiScale);
		submitGuiRun(gui, layout(text), originX, originY, leftColor, false, gradient);
		gui.pose().popMatrix();
	}

	public Identifier atlasId() {
		return textureId;
	}

	public void submitWorldText(PoseStack pose, SubmitNodeCollector collector, String text,
	                            float x, float y, int color, boolean shadow) {
		if (text == null || text.isEmpty()) return;
		layout(text);
		if (dirty) upload();

		int baseArgb = color == 0 ? 0xFFFFFFFF : color;
		collector.submitCustomGeometry(pose, Layers.worldFont(textureId), (worldPose, buffer) -> {
			if (shadow) {
				int shadowAlpha = Math.max(0x30, (int) (((baseArgb >>> 24) & 255) * 0.38f));
				emitWorld(buffer, worldPose, text, x + 0.6f, y + 0.7f, shadowAlpha << 24);
			}
			emitWorld(buffer, worldPose, text, x, y, baseArgb);
		});
	}

	public void submitWorldText(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers,
	                            String text, float x, float y, int color, boolean shadow) {
		if (text == null || text.isEmpty()) return;
		layout(text);
		if (dirty) upload();

		int baseArgb = color == 0 ? 0xFFFFFFFF : color;
		VertexConsumer buffer = buffers.getBuffer(Layers.worldFont(textureId));
		PoseStack.Pose entry = pose.last();
		if (shadow) {
			int shadowAlpha = Math.max(0x30, (int) (((baseArgb >>> 24) & 255) * 0.38f));
			emitWorld(buffer, entry, text, x + 0.6f, y + 0.7f, shadowAlpha << 24);
		}
		emitWorld(buffer, entry, text, x, y, baseArgb);
	}

	private void emitBatch(BatchRenderer batch, String text, float originX, float originY, int baseArgb,
	                       boolean shadow, float guiScale, Gradient gradient) {
		float inv = 1.0f / guiScale;
		walkGlyphs(text, baseArgb, shadow, (glyph, cursor, lineY, argb) -> {
			float drawX = cursor + glyph.xOffset;
			float drawY = lineY + glyph.yOffset;
			float lx0 = originX + drawX * inv;
			float ly0 = originY + drawY * inv;
			float lx1 = originX + (drawX + glyph.width) * inv;
			float ly1 = originY + (drawY + glyph.height) * inv;
			float u0 = glyph.u / ATLAS_SIZE;
			float v0 = glyph.v / ATLAS_SIZE;
			float u1 = (glyph.u + glyph.width) / ATLAS_SIZE;
			float v1 = (glyph.v + glyph.height) / ATLAS_SIZE;
			int leftColor = gradient == null ? argb : gradient.at(cursor);
			int rightColor = gradient == null ? argb : gradient.at(cursor + glyph.advance);
			batch.submitGlyph(textureId, lx0, ly0, lx1, ly1, u0, v0, u1, v1, leftColor, rightColor);
		});
	}

	private void emitWorld(VertexConsumer buffer, PoseStack.Pose pose, String text,
	                       float originX, float originY, int baseArgb) {
		float inverseScale = 1.0f / guiScale();
		walkGlyphs(text, baseArgb, false, (glyph, cursor, lineY, argb) -> {
			float x0 = originX + (cursor + glyph.xOffset) * inverseScale;
			float y0 = originY + (lineY + glyph.yOffset) * inverseScale;
			float x1 = originX + (cursor + glyph.xOffset + glyph.width) * inverseScale;
			float y1 = originY + (lineY + glyph.yOffset + glyph.height) * inverseScale;
			float u0 = glyph.u / ATLAS_SIZE;
			float v0 = glyph.v / ATLAS_SIZE;
			float u1 = (glyph.u + glyph.width) / ATLAS_SIZE;
			float v1 = (glyph.v + glyph.height) / ATLAS_SIZE;

			buffer.addVertex(pose, x0, y0, 0.0f).setUv(u0, v0).setColor(argb);
			buffer.addVertex(pose, x0, y1, 0.0f).setUv(u0, v1).setColor(argb);
			buffer.addVertex(pose, x1, y1, 0.0f).setUv(u1, v1).setColor(argb);
			buffer.addVertex(pose, x1, y0, 0.0f).setUv(u1, v0).setColor(argb);
		});
	}

	private void drawPhysical(GuiGraphics gui, String text, int x, int y, int color, boolean shadow) {
		int baseArgb = color == 0 ? 0xFFFFFFFF : color;
		submitGuiRun(gui, layout(text), x, y, baseArgb, shadow, null);
	}

	private void submitGuiRun(GuiGraphics gui, Layout layout, int x, int y, int argb,
	                          boolean shadow, Gradient gradient) {
		if (layout.glyphs.length == 0) return;
		int lineHeight = height();
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
		for (PositionedGlyph placed : layout.glyphs) {
			Glyph g = placed.glyph;
			int gx = Math.round(x + placed.x + g.xOffset);
			int gy = y + placed.line * lineHeight + g.yOffset;
			minX = Math.min(minX, gx); minY = Math.min(minY, gy);
			maxX = Math.max(maxX, gx + g.width); maxY = Math.max(maxY, gy + g.height);
		}
		Matrix3x2f pose = new Matrix3x2f(gui.pose());
		ScreenRectangle scissor = gui.scissorStack.peek();
		ScreenRectangle bounds = new ScreenRectangle(minX, minY, maxX - minX, maxY - minY).transformMaxBounds(pose);
		if (scissor != null) bounds = scissor.intersection(bounds);
		if (bounds == null) return;
		gui.guiRenderState.submitGuiElement(new FontRunRenderState(
				TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler()), scissor, bounds, buffer -> {
			for (PositionedGlyph placed : layout.glyphs) {
				Glyph g = placed.glyph;
				float x0 = Math.round(x + placed.x + g.xOffset);
				float y0 = y + placed.line * lineHeight + g.yOffset;
				float x1 = x0 + g.width, y1 = y0 + g.height;
				float u0 = g.u / ATLAS_SIZE, v0 = g.v / ATLAS_SIZE;
				float u1 = (g.u + g.width) / ATLAS_SIZE, v1 = (g.v + g.height) / ATLAS_SIZE;
				int color = gradient == null ? placed.color(argb, shadow) : gradient.at(placed.x + g.advance * 0.5f);
				buffer.addVertexWith2DPose(pose, x0, y0).setUv(u0, v0).setColor(color);
				buffer.addVertexWith2DPose(pose, x0, y1).setUv(u0, v1).setColor(color);
				buffer.addVertexWith2DPose(pose, x1, y1).setUv(u1, v1).setColor(color);
				buffer.addVertexWith2DPose(pose, x1, y0).setUv(u1, v0).setColor(color);
			}
		}));
	}

	private void walkGlyphs(String text, int baseArgb, boolean shadow, GlyphSink sink) {
		int lineHeight = height();
		for (PositionedGlyph placed : layout(text).glyphs) {
			sink.glyph(placed.glyph, placed.x, placed.line * lineHeight, placed.color(baseArgb, shadow));
		}
	}

	private Layout layout(String text) {
		Layout cached = layouts.get(text);
		if (cached != null) return cached;
		ensureGlyphs(text);
		ArrayList<PositionedGlyph> placed = new ArrayList<>();
		float cursor = 0.0f, max = 0.0f;
		int line = 0, rgb = -1;
		for (int i = 0; i < text.length();) {
			int cp = text.codePointAt(i);
			if (cp == '§' && i + 1 < text.length() && isFormatCode(text.charAt(i + 1))) {
				char code = Character.toLowerCase(text.charAt(i + 1));
				if (code == 'r') rgb = -1;
				else if (COLOR_CODES.containsKey(code)) rgb = COLOR_CODES.get(code);
				i += 2;
				continue;
			}
			i += Character.charCount(cp);
			if (cp == '\n') {
				max = Math.max(max, cursor); cursor = 0.0f; line++; continue;
			}
			Glyph glyph = glyphs.get(cp);
			if (glyph == null) continue;
			if (glyph.width > 0 && glyph.height > 0) placed.add(new PositionedGlyph(glyph, cursor, line, rgb));
			cursor += glyph.advance;
		}
		Layout result = new Layout(placed.toArray(PositionedGlyph[]::new), Math.max(max, cursor));
		if (text.length() <= 1024) {
			layouts.put(text, result);
			cachedCharacters += text.length();
			while (layouts.size() > MAX_LAYOUTS || cachedCharacters > MAX_CACHED_CHARACTERS) {
				var iterator = layouts.entrySet().iterator();
				cachedCharacters -= iterator.next().getKey().length();
				iterator.remove();
			}
		}
		return result;
	}

	private record Layout(PositionedGlyph[] glyphs, float width) { }
	private record PositionedGlyph(Glyph glyph, float x, int line, int rgb) {
		private int color(int base, boolean shadow) {
			return shadow || rgb == -1 ? base : (base & 0xFF000000) | rgb;
		}
	}

	private float physicalWidth(String text) {
		return layout(text).width;
	}

	public float inkCenterShift(String text) {
		float advance = physicalWidth(text);
		if (advance <= 0.0f) return 0.0f;

		float inkMin = Float.MAX_VALUE;
		float inkMax = -Float.MAX_VALUE;
		float cursor = 0.0f;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			if (cp == '§' && i + 1 < text.length() && isFormatCode(text.charAt(i + 1))) {
				i += 2;
				continue;
			}
			i += Character.charCount(cp);
			if (cp == '\n') {
				cursor = 0.0f;
				continue;
			}
			Glyph glyph = glyphs.get(cp);
			if (glyph == null) continue;
			if (glyph.width > 0) {
				inkMin = Math.min(inkMin, cursor + glyph.xOffset);
				inkMax = Math.max(inkMax, cursor + glyph.xOffset + glyph.width);
			}
			cursor += glyph.advance;
		}
		if (inkMin > inkMax) return 0.0f;
		return ((inkMin + inkMax) * 0.5f - advance * 0.5f) / guiScale();
	}

	@FunctionalInterface
	private interface GlyphSink {
		void glyph(Glyph glyph, float cursor, float lineY, int argb);
	}

	private record Gradient(int leftColor, int rightColor, float total) {
		private int at(float x) {
			float t = Math.max(0.0f, Math.min(1.0f, x / total));
			int a = lerp((leftColor >>> 24) & 255, (rightColor >>> 24) & 255, t);
			int r = lerp((leftColor >>> 16) & 255, (rightColor >>> 16) & 255, t);
			int g = lerp((leftColor >>> 8) & 255, (rightColor >>> 8) & 255, t);
			int b = lerp(leftColor & 255, rightColor & 255, t);
			return (a << 24) | (r << 16) | (g << 8) | b;
		}

		private static int lerp(int from, int to, float t) {
			return from + Math.round((to - from) * t);
		}
	}

	public int width(String text) {
		if (text == null || text.isEmpty()) return 0;
		return Math.round(layout(text).width / guiScale());
	}

	public int height() {
		return Math.round(renderHeight / guiScale());
	}

	@Override
	public void close() {
		layouts.clear();
		cachedCharacters = 0;
		graphics.dispose();
		mc.getTextureManager().release(textureId);
		nativeImage.close();
	}

	private void ensureGlyphs(String text) {
		for (int i = 0; i < text.length();) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if (cp != '\n' && !glyphs.containsKey(cp)) addGlyph(cp);
		}
	}

	private void addGlyph(int codePoint) {
		if (Character.isWhitespace(codePoint)) {
			FontMetrics fm = chooseMetrics(codePoint);
			glyphs.put(codePoint, new Glyph(0, 0, 0, 0, Math.max(4.0f, fm.charWidth(' ')), 0, 0));
			return;
		}

		Font chosenFont = chooseFont(codePoint);
		FontMetrics chosenMetrics = chosenFont == fallbackFont ? fallbackMetrics : metrics;

		String value = new String(Character.toChars(codePoint));
		FontRenderContext context = graphics.getFontRenderContext();
		Rectangle2D bounds = chosenFont.getStringBounds(value, context);
		int glyphWidth = Math.max(1, (int) Math.ceil(bounds.getWidth()) + PADDING * 2);
		int glyphHeight = Math.max(1, (int) Math.ceil(bounds.getHeight()) + PADDING * 2);

		if (cursorX + glyphWidth >= ATLAS_SIZE) {
			cursorX = PADDING;
			cursorY += rowHeight;
			rowHeight = glyphHeight;
		}

		if (cursorY + glyphHeight >= ATLAS_SIZE) {
			glyphs.put(codePoint, new Glyph(0, 0, 0, 0, Math.max(0.0f, chosenMetrics.stringWidth(value)), 0, 0));
			return;
		}

		graphics.setFont(chosenFont);
		graphics.setColor(Color.WHITE);
		graphics.drawString(value, cursorX + PADDING, cursorY + PADDING + chosenMetrics.getAscent());

		float advance = (float) chosenMetrics.getStringBounds(value, graphics).getWidth();
		glyphs.put(codePoint, new Glyph(cursorX, cursorY, glyphWidth, glyphHeight, advance, -PADDING, -PADDING));

		cursorX += glyphWidth + PADDING;
		rowHeight = Math.max(rowHeight, glyphHeight);
		dirtyX0 = Math.min(dirtyX0, cursorX - glyphWidth - PADDING);
		dirtyY0 = Math.min(dirtyY0, cursorY);
		dirtyX1 = Math.max(dirtyX1, cursorX - PADDING);
		dirtyY1 = Math.max(dirtyY1, cursorY + glyphHeight);
		dirty = true;
	}

	private Font chooseFont(int codePoint) {
		if (font.canDisplay(codePoint)) return font;
		if (fallbackFont != null && fallbackFont.canDisplay(codePoint)) return fallbackFont;
		return font;
	}

	private FontMetrics chooseMetrics(int codePoint) {
		Font chosenFont = chooseFont(codePoint);
		return chosenFont == fallbackFont ? fallbackMetrics : metrics;
	}

	private void upload() {
		if (!dirty) return;
		int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		for (int y = dirtyY0; y < dirtyY1; y++) {
			for (int x = dirtyX0; x < dirtyX1; x++) {
				nativeImage.setPixel(x, y, pixels[y * ATLAS_SIZE + x]);
			}
		}

		RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.getTexture(), nativeImage,
				0, 0, dirtyX0, dirtyY0, dirtyX1 - dirtyX0, dirtyY1 - dirtyY0, dirtyX0, dirtyY0);
		dirty = false;
		dirtyX0 = dirtyY0 = ATLAS_SIZE;
		dirtyX1 = dirtyY1 = 0;
	}

	private float guiScale() {
		return Math.max(1.0f, (float) mc.getWindow().getGuiScale());
	}

	private record Glyph(float u, float v, int width, int height, float advance, int xOffset, int yOffset) {
	}
}
