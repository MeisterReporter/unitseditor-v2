package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.docs.Handbook.Page;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandbookTest {

    private static final Pattern LINK = Pattern.compile("\\]\\((ue:[^)]+)\\)");
    private final DocsService docs = DocsService.getInstance();
    private final Handbook handbook = new Handbook(docs, Locale.US);

    private static void collect(Page page, List<Page> target) {
        target.add(page);
        page.children().forEach(child -> collect(child, target));
    }

    @Test
    void everyEntryHasAPageAndEveryLinkLeadsToOne() {
        List<Page> pages = new ArrayList<>();
        collect(handbook.start(), pages);
        for (DocEntry entry : docs.entries()) assertNotNull(handbook.pageOf(entry), entry.kind() + " " + entry);
        Set<String> broken = new HashSet<>();
        for (Page page : pages) {
            if (page != handbook.start()) assertTrue(page.parent().children().contains(page), page.id());
            Matcher link = LINK.matcher(page.markdown());
            while (link.find()) {
                String id = switch (DocLinks.parse(link.group(1))) {
                    case DocLinks.Target.Entry(String e) -> e;
                    case DocLinks.Target.Handbook(String h) -> h;
                    default -> "";
                };
                if (handbook.find(id) == null) broken.add(page.id() + " -> " + id);
            }
        }
        assertEquals(Set.of(), broken);
    }

    @Test
    void chaptersAreShortEnoughToBrowse() {
        List<Page> pages = new ArrayList<>();
        collect(handbook.start(), pages);
        List<String> long_ = pages.stream().filter(p -> p.children().size() > 200)
                .map(p -> p.id() + " " + p.children().size()).toList();
        assertEquals(List.of(), long_);
        assertEquals(5, handbook.start().children().size());
    }

    @Test
    void findsPagesByNameAndSearch() {
        Page speed = handbook.find("GameObject/Max_Speed");
        assertEquals(List.of("start", "xml", "xml/group/Game objects", "xml/GameObject", "xml/GameObject/movement",
                "GameObject/Max_Speed"), speed.path().stream().map(Page::id).toList());
        assertEquals(speed, handbook.search("Max_Speed", 10).getFirst());
        assertTrue(handbook.search("shields and health", 10).stream().anyMatch(p -> p.id().startsWith("guides/")));
        assertFalse(handbook.find("HARD_POINT_ENGINE").children().isEmpty() && handbook.find("HARD_POINT_ENGINE")
                .entry() != null, "a value is on the page of its list");
    }
}
