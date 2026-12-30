package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodRules;

import java.util.Random;

public class RandomChance {

    private final double percent;

    // Grabbed from Numin's snippet code
    
    public RandomChance(double percent) {
        this.percent = percent;
    }

    public boolean chanceReached() {
        int randomInt = new Random().nextInt(1000);
        return BloodRules.affinity_chance(randomInt, percent);
    }

}
