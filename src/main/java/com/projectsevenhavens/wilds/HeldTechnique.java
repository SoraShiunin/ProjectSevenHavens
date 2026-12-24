package com.projectsevenhavens.wilds;

import com.projectsevenhavens.ability.Ability;

/** Only the preparation belongs to the held slot. A released effect owns its own lifetime. */
public interface HeldTechnique extends Ability {
    boolean holding();
    default void punch() {}
    default void release() { remove(); }
}
