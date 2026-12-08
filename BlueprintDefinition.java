package com.kodari.lostknowledge;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public final class BlueprintDefinition {
    public final String id;
    public final String name;
    public final String color;
    public final String rarity;
    public final String category;
    public final String description;
    public final String discoveryHint;
    public final String itemMaterial;
    public final String recipeResult;
}