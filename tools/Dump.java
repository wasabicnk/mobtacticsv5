package com.mobtactics.core;

public class Dump {
    public static void main(String[] a) {
        System.out.println("| Cost | Champion | Origin | Class | Ability |");
        System.out.println("|---|---|---|---|---|");
        for (Champ c : Champ.ALL)
            System.out.println("| " + c.cost + " | " + c.name + " | " + c.origin.label + " | " + c.role.label + " | " + c.abName + " (" + c.ab.name().toLowerCase() + ") |");
        System.out.println();
        for (Trait t : Trait.values()) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < t.breaks.length; i++) b.append(i > 0 ? "/" : "").append(t.breaks[i]);
            System.out.println("| " + t.label + " | " + (t.origin ? "Origin" : "Class") + " | " + b + " | " + t.desc + " |");
        }
    }
}
