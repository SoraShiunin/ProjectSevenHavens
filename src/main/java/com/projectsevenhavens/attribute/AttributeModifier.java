package com.projectsevenhavens.attribute;

import com.projectsevenhavens.util.BloodRules;
public enum AttributeModifier {

	ADDITION, SUBTRACTION, MULTIPLICATION, DIVISION, SET;

	private final AttributeModifierMethod modifier = this::applyTyped;

	private Number applyTyped(final Number oldValue, final Number change) {
		if (this == SET) return change;
		if (oldValue instanceof Double)
			return BloodRules.general_attribute(ordinal(), oldValue.doubleValue(), change.doubleValue());
		if (oldValue instanceof Float)
			return BloodRules.general_attribute_float(ordinal(), oldValue.floatValue(), change.floatValue());
		// Integral +/- use the original integer widths. Multiplication and
		// division promote to double before Java's saturating narrowing cast.
		if (oldValue instanceof Long) {
			if (this == ADDITION || this == SUBTRACTION)
				return BloodRules.general_attribute_int(ordinal(), oldValue.longValue(), change.longValue());
			return (long) BloodRules.general_attribute(ordinal(), oldValue.longValue(), change.doubleValue());
		}
		if (oldValue instanceof Integer) {
			if (this == ADDITION || this == SUBTRACTION)
				return (int) BloodRules.general_attribute_int(ordinal(), oldValue.intValue(), change.intValue());
			return (int) BloodRules.general_attribute(ordinal(), oldValue.intValue(), change.doubleValue());
		}
		return 0;
	}

	public AttributeModifierMethod getModifier() {
		return this.modifier;
	}

	public Number performModification(final Number oldValue, final Number modifier) {
		if (this == DIVISION && modifier.doubleValue() == 0) {
			throw new IllegalArgumentException("Attribute modifier for DIVISION cannot be zero!");
		}
		return this.modifier.performModification(oldValue, modifier);
	}

	/**
	 * Functional interface for modifying fields with the {@link Attribute}
	 * annotation
	 */
	@FunctionalInterface
	public interface AttributeModifierMethod {

		public Number performModification(Number oldValue, Number modifier);

	}

}
