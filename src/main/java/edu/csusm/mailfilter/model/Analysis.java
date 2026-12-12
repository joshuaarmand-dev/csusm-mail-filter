package edu.csusm.mailfilter.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Result of a scan. Every message is in exactly one category, and so in
 * exactly one of the three main tabs.
 */
public class Analysis {
    private final Map<Category, List<Msg>> byCategory = new EnumMap<>(Category.class);

    public Analysis() {
        for (Category category : Category.values()) {
            byCategory.put(category, new ArrayList<>());
        }
    }

    public void add(Msg msg) {
        byCategory.get(msg.category).add(msg);
    }

    /** Messages in one sub-tab, e.g. Safe / Canvas. */
    public List<Msg> get(Category category) {
        return byCategory.get(category);
    }

    /** Every message in one main tab, in category order. */
    public List<Msg> inGroup(Category.Group group) {
        List<Msg> out = new ArrayList<>();

        for (Category category : Category.values()) {
            if (category.group == group) {
                out.addAll(byCategory.get(category));
            }
        }

        return out;
    }

    public List<Msg> safe() {
        return inGroup(Category.Group.SAFE);
    }

    public List<Msg> unfiltered() {
        return inGroup(Category.Group.UNFILTERED);
    }

    public List<Msg> unsafe() {
        return inGroup(Category.Group.UNSAFE);
    }

    public int total() {
        int total = 0;

        for (List<Msg> messages : byCategory.values()) {
            total += messages.size();
        }

        return total;
    }
}
