package com.projectsevenhavens.ability;

import java.util.List;

/** A move available through a confirmed partnership or operator solo mode. */
public interface TeamComboAbility extends Ability {
    default String teamComboName() {
        return getName().replaceAll("(?<=[a-z])(?=[A-Z])", " ");
    }

    /** Only moves that can hand the roles to one operator advertise this sequence. */
    default List<String> soloInstructions() { return List.of(); }
}
