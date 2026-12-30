package studio.booger.features.settings;

import studio.booger.event.impl.ClientEvent;
import studio.booger.features.Feature;
import studio.booger.features.modules.client.ClientSetting;
import studio.booger.features.modules.client.DescModule;
import studio.booger.util.lang.Translations;
import org.joml.Vector2f;

import java.awt.*;
import java.util.Objects;
import java.util.function.Predicate;

import static studio.booger.util.traits.Util.EVENT_BUS;

public class Setting<T> {
    private final String name;
    private final T defaultValue;
    private T value;
    private T plannedValue;
    private T min;
    private T max;
    private T step;
    private T sliderMin;
    private T sliderMax;
    private boolean hasRestriction;
    private Predicate<T> visibility;
    private String description;
    private Feature feature;
    private boolean expanded;
    private Setting<?> parent;
    private boolean hasChildren;

    public Setting(String name, T defaultValue) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.plannedValue = defaultValue;
        this.description = "";
    }

    public Setting(String name, T defaultValue, String description) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.plannedValue = defaultValue;
        this.description = description;
    }

    public Setting(String name, T defaultValue, T min, T max, String description) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.min = min;
        this.max = max;
        this.plannedValue = defaultValue;
        this.description = description;
        this.hasRestriction = true;
    }

    public Setting(String name, T defaultValue, T min, T max) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.min = min;
        this.max = max;
        this.plannedValue = defaultValue;
        this.description = "";
        this.hasRestriction = true;
    }

    public Setting(String name, T defaultValue, T min, T max, T step) {
        this(name, defaultValue, min, max);
        this.step = step;
    }

    public Setting(String name, T defaultValue, T min, T max, Predicate<T> visibility, String description) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.min = min;
        this.max = max;
        this.plannedValue = defaultValue;
        this.visibility = visibility;
        this.description = description;
        this.hasRestriction = true;
    }

    public Setting(String name, T defaultValue, T min, T max, Predicate<T> visibility) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.min = min;
        this.max = max;
        this.plannedValue = defaultValue;
        this.visibility = visibility;
        this.description = "";
        this.hasRestriction = true;
    }

    public Setting(String name, T defaultValue, Predicate<T> visibility) {
        this.name = name;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        this.visibility = visibility;
        this.plannedValue = defaultValue;
    }

    public String getName() {
        return this.name;
    }

    public T getValue() {
        if (this.value == null) {
            this.value = this.defaultValue;
        }
        return this.value;
    }

    public void setValue(T value) {
        this.setPlannedValue(value);
        if (this.hasRestriction) {
            if (((Number) this.min).floatValue() > ((Number) value).floatValue()) {
                this.setPlannedValue(this.min);
            }
            if (((Number) this.max).floatValue() < ((Number) value).floatValue()) {
                this.setPlannedValue(this.max);
            }
        }
        ClientEvent event = new ClientEvent(this);
        EVENT_BUS.post(event);
        if (!event.isCancelled()) {
            this.value = this.plannedValue;
        } else {
            this.plannedValue = this.value;
        }
    }

    public void reset() {
        setValue(getDefaultValue());
    }

    public T getPlannedValue() {
        return this.plannedValue;
    }

    public void setPlannedValue(T value) {
        this.plannedValue = value;
    }

    public T getMin() {
        return this.min;
    }

    public void setMin(T min) {
        this.min = min;
    }

    public T getMax() {
        return this.max;
    }

    public void setMax(T max) {
        this.max = max;
    }

    public T getStep() {
        return this.step;
    }

    public Setting<T> sliderRange(T min, T max) {
        this.sliderMin = min;
        this.sliderMax = max;
        return this;
    }

    public T getSliderMin() {
        return this.sliderMin != null ? this.sliderMin : this.min;
    }

    public T getSliderMax() {
        return this.sliderMax != null ? this.sliderMax : this.max;
    }

    public void setValueNoEvent(T value) {
        this.setPlannedValue(value);
        if (this.hasRestriction) {
            if (((Number) this.min).floatValue() > ((Number) value).floatValue()) {
                this.setPlannedValue(this.min);
            }
            if (((Number) this.max).floatValue() < ((Number) value).floatValue()) {
                this.setPlannedValue(this.max);
            }
        }
        this.value = this.plannedValue;
    }

    public Feature getFeature() {
        return this.feature;
    }

    public void setFeature(Feature feature) {
        this.feature = feature;
    }

    public int getEnum(String input) {
        for (int i = 0; i < this.value.getClass().getEnumConstants().length; ++i) {
            Enum<?> e = (Enum<?>) this.value.getClass().getEnumConstants()[i];
            if (!e.name().equalsIgnoreCase(input)) continue;
            return i;
        }
        return -1;
    }

    @SuppressWarnings("unchecked")
    public void setEnumValue(String value) {
        for (Enum<?> e : ((Enum<?>) this.value).getClass().getEnumConstants()) {
            if (!e.name().equalsIgnoreCase(value)) continue;
            this.value = (T) e;
        }
    }

    public String currentEnumName() {
        return EnumConverter.getProperName((Enum<?>) this.value);
    }

    public int currentEnum() {
        return EnumConverter.currentEnum((Enum<?>) this.value);
    }

    @SuppressWarnings("unchecked")
    public void increaseEnum() {
        this.plannedValue = (T) EnumConverter.increaseEnum((Enum<?>) this.value);
        ClientEvent event = new ClientEvent(this);
        EVENT_BUS.post(event);
        if (!event.isCancelled()) {
            this.value = this.plannedValue;
        } else {
            this.plannedValue = this.value;
        }
    }

    @SuppressWarnings("unchecked")
    public void increaseEnumNoEvent() {
        this.value = (T) EnumConverter.increaseEnum((Enum<?>) this.value);
    }

    public String getType() {
        if (this.isEnumSetting()) {
            return "Enum";
        }
        if (this.isColorSetting()) {
            return "Color";
        }
        if (this.isVec2fSetting()) {
            return "Pos";
        }

        if (this.defaultValue instanceof Bind) {
            return "Bind";
        }
        return this.getClassName(this.defaultValue);
    }

    public <K> String getClassName(K value) {
        return value.getClass().getSimpleName();
    }

    public String getDescription() {
        String fallback = Objects.requireNonNullElse(this.description, "");
        String owner = ownerName();
        if (owner == null) return fallback;
        return Translations.resolve(DescModule.descLanguage(),
                Translations.settingDescKey(owner, getName()), fallback);
    }

    public String getDisplayName() {
        String owner = ownerName();
        if (owner == null) return getName();
        return Translations.resolve(ClientSetting.nameLanguage(),
                Translations.settingNameKey(owner, getName()), getName());
    }

    private String ownerName() {
        return this.feature == null ? null : this.feature.getName();
    }

    public Setting<T> description(String description) {
        this.description = Objects.requireNonNullElse(description, "");
        return this;
    }

    public void setDescription(String description) {
        this.description = Objects.requireNonNullElse(description, "");
    }

    public boolean hasDescription() {
        return !this.getDescription().isBlank();
    }

    public boolean isNumberSetting() {
        return this.value instanceof Number;
    }

    public boolean isEnumSetting() {
        return this.value instanceof Enum<?>;
    }

    public boolean isStringSetting() {
        return this.value instanceof String;
    }

    public boolean isColorSetting() {
        return this.value instanceof java.awt.Color;
    }

    public boolean isVec2fSetting() {
        return this.value instanceof Vector2f;
    }

    public T getDefaultValue() {
        return this.defaultValue;
    }

    public String getValueAsString() {
        if (value instanceof Color color) {
            return "%d, %d, %d".formatted(color.getRed(), color.getGreen(), color.getBlue());
        }
        return this.value.toString();
    }

    public boolean hasRestriction() {
        return this.hasRestriction;
    }

    public void setVisibility(Predicate<T> visibility) {
        this.visibility = visibility;
    }

    public boolean isVisible() {
        for (Setting<?> ancestor = parent; ancestor != null; ancestor = ancestor.parent) {
            Object parentValue = ancestor.getValue();
            if (parentValue instanceof Boolean && !((Boolean) parentValue)) {
                return false;
            }
            if (!ancestor.isExpanded()) {
                return false;
            }
        }
        return this.visibility == null || this.visibility.test(this.getValue());
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean expanded) {
        this.expanded = expanded;
    }

    public void toggleExpanded() {
        this.expanded = !this.expanded;
    }

    public Setting<?> getParent() {
        return parent;
    }

    public boolean hasChildren() {
        return hasChildren;
    }

    public Setting<T> setParent(Setting<?> parent) {
        this.parent = parent;
        if (parent != null) parent.hasChildren = true;
        return this;
    }
}
