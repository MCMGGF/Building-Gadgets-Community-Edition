package com.direwolf20.buildinggadgets.common.jobs;

import com.google.common.collect.ImmutableList;

import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

public final class PlacementPlan implements Iterable<PlacementAction> {
    private static final PlacementPlan EMPTY = new PlacementPlan(Collections.emptyList());

    private final ImmutableList<PlacementAction> actions;

    private PlacementPlan(Collection<PlacementAction> actions) {
        this.actions = ImmutableList.copyOf(actions);
    }

    public static PlacementPlan empty() {
        return EMPTY;
    }

    public static PlacementPlan copyOf(Collection<PlacementAction> actions) {
        if (actions.isEmpty())
            return empty();
        return new PlacementPlan(actions);
    }

    public List<PlacementAction> getActions() {
        return actions;
    }

    public int size() {
        return actions.size();
    }

    public boolean isEmpty() {
        return actions.isEmpty();
    }

    @Override
    public Iterator<PlacementAction> iterator() {
        return actions.iterator();
    }
}
