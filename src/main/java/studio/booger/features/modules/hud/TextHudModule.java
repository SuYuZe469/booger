package studio.booger.features.modules.hud;

import studio.booger.event.impl.render.Render2DEvent;
import studio.booger.features.modules.client.HudModule;
import studio.booger.features.settings.Setting;
import studio.booger.util.font.FontRenderUtil;
import org.joml.Vector2f;

import java.awt.Color;

abstract class TextHudModule extends HudModule {
    public final Setting<Color> color = color("Color", Color.WHITE);
    public final Setting<Boolean> shadow = bool("Shadow", true);

    protected TextHudModule(String name, String description, float defaultX, float defaultY) {
        super(name, description, 80.0f, 10.0f);
        pos.setValueNoEvent(new Vector2f(defaultX, defaultY));
    }

    @Override
    protected void render(Render2DEvent event) {
        super.render(event);
        String text = text();
        if (text == null || text.isBlank()) return;

        FontRenderUtil.draw(event.getContext(), text, getX(), getY(), color.getValue().getRGB(), shadow.getValue());
        setWidth(FontRenderUtil.width(text));
        setHeight(FontRenderUtil.height());
    }

    protected abstract String text();
}
