package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.net.ClientPackLangOverlay;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.LabelOverflow;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreBox;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreModal;
import dev.hiore.components.OreSegmentedControl;
import dev.hiore.components.OreTextField;
import dev.hiore.components.Orientation;
import dev.hiore.components.InputValidation;
import dev.hiore.components.OverlayManager;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.TypeRole;
import java.util.ArrayList;
import java.util.List;

/**
 * 640×360 list modal shared by “all vehicles” and “favorites”.
 *
 * <p>Cards are a fixed 5×2 grid. Because the 26.2 PIP submission cannot follow
 * {@code OreScrollPane}'s transform, the modal pages the grid while drawing a scrollbar-like
 * indicator; model previews therefore stay pixel-aligned with their cards.</p>
 */
final class VehicleListModal {
    private static final float MODAL_W = 640f;
    private static final float MODAL_H = 360f;
    private static final int COLUMNS = 5;
    private static final int ROWS = 2;
    private static final int PAGE_SIZE = COLUMNS * ROWS;
    private static final float[] COLUMN_X = {27f, 148f, 268f, 389f, 509f};
    private static final float[] ROW_Y = {14f, 146f};

    private final VehicleGarageScreen screen;
    private final ComponentContext context;
    private final boolean favoritesOnly;
    private final OreBox content;
    private final OreModal modal;
    private final ListChrome chrome;
    private final List<VehicleCardWidget> cards = new ArrayList<>();
    private OreTextField searchField;
    private SearchHint searchHint;
    private OreSegmentedControl typeFilter;
    private OreLabel emptyLabel;
    private int page;
    private int lastFilter = -1;
    private String lastSearch = "";

    VehicleListModal(VehicleGarageScreen screen, ComponentContext context, boolean favoritesOnly) {
        this.screen = screen;
        this.context = context;
        this.favoritesOnly = favoritesOnly;
        this.content = new OreBox(context);
        this.chrome = new ListChrome(context);
        this.chrome.setOnPageChanged(() -> {
            page = chrome.pageIndex();
            rebuildCards();
        });
        content.addChild(chrome);
        this.modal = new OreModal(context,
                new LiteralText(favoritesOnly
                        ? GarageTexts.tr("flymetothemcoo.gui.favorites.title", "收藏载具列表")
                        : GarageTexts.tr("flymetothemcoo.gui.list.title", "全部载具列表")),
                content, MODAL_W, MODAL_H);
        modal.setShowHeader(true);
        modal.setShowCloseButton(true);
        modal.setCloseOnBackdropClick(true);
        modal.setOnClose(screen::onListClosed);
        buildFilters();
        rebuildCards();
    }

    OreModal modal() {
        return modal;
    }

    void open() {
        modal.setOpen(true);
        screen.overlayManager().push(modal, OverlayManager.Layer.MODAL);
    }

    void close() {
        modal.setOpen(false);
        screen.overlayManager().remove(modal);
    }

    boolean isOpen() {
        return modal.isOpen();
    }

    /** Drops the lower-layer search caret while the stacked unlock modal is shown. */
    void clearFocus() {
        if (searchField != null) {
            searchField.setFocused(false);
        }
    }

    void update(GuiStatePayload state) {
        rebuildCards();
    }

    void poll() {
        if (searchField == null || typeFilter == null) {
            return;
        }
        String search = searchField.text();
        int filter = typeFilter.selected();
        if (!search.equals(lastSearch) || filter != lastFilter) {
            lastSearch = search;
            lastFilter = filter;
            page = 0;
            rebuildCards();
        }
    }

    private void buildFilters() {
        searchField = new OreTextField(context, InputValidation.SEARCH, 64);
        searchField.setText(lastSearch);
        place(searchField, 14f, 314f, 430f, 20f);
        content.addChild(searchField);
        searchHint = new SearchHint(context, searchField);
        place(searchHint, 17f, 319f, 220f, 12f);
        content.addChild(searchHint);

        typeFilter = new OreSegmentedControl(context, Orientation.HORIZONTAL,
                List.of(new LiteralText(GarageTexts.tr("flymetothemcoo.gui.filter.all", "全部")),
                        new LiteralText(GarageTexts.tr("flymetothemcoo.gui.filter.air", "飞行载具")),
                        new LiteralText(GarageTexts.tr("flymetothemcoo.gui.filter.ground", "地面载具"))));
        typeFilter.select(0);
        place(typeFilter, 458f, 314f, 168f, 20f);
        content.addChild(typeFilter);
        lastFilter = 0;
    }

    private void rebuildCards() {
        for (VehicleCardWidget card : cards) {
            content.removeChild(card);
        }
        cards.clear();
        if (emptyLabel != null) {
            content.removeChild(emptyLabel);
            emptyLabel = null;
        }

        GuiStatePayload state = screen.state();
        List<DefView> defs = GarageViewLogic.filterDefs(state.defs(), lastSearch, lastFilter,
                def -> ClientPackLangOverlay.resolve(def.nameKey(), def.name()));
        if (favoritesOnly) {
            List<DefView> favorites = new ArrayList<>();
            for (DefView def : defs) {
                if (GarageViewLogic.isFavorite(state.favorites(), def.id())) {
                    favorites.add(def);
                }
            }
            defs = favorites;
        }
        chrome.setPages(Math.max(1, (defs.size() + PAGE_SIZE - 1) / PAGE_SIZE));
        page = Math.max(0, Math.min(page, chrome.pageCount() - 1));
        chrome.setPage(page);
        int start = page * PAGE_SIZE;
        int end = Math.min(defs.size(), start + PAGE_SIZE);
        for (int i = start; i < end; i++) {
            DefView def = defs.get(i);
            int slot = i - start;
            float x = COLUMN_X[slot % COLUMNS];
            float y = ROW_Y[slot / COLUMNS];
            InstView instance = GarageViewLogic.firstInstance(state.instances(), def.id());
            boolean locked = !def.unlocked();
            String name = ClientPackLangOverlay.resolve(def.nameKey(), def.name());
            VehicleCardWidget card = new VehicleCardWidget(context, def.id(), name, locked,
                    GuiItemHelper.modelId(def.id()), () -> onCard(def, instance));
            card.place(x, y);
            content.addChild(card);
            cards.add(card);
        }
        if (defs.isEmpty()) {
            String emptyText = GarageTexts.tr("flymetothemcoo.gui.list.empty", "暂无匹配载具");
            float textWidth = context.textMeasurer()
                    .measure(new LiteralText(emptyText), TypeRole.BODY, 0f).width();
            float labelWidth = Math.max(1f, (float) Math.ceil(textWidth));
            emptyLabel = new OreLabel(context,
                    new LiteralText(emptyText),
                    TypeRole.BODY, LabelOverflow.ELLIPSIS, Math.max(1, Math.round(labelWidth)));
            place(emptyLabel, (MODAL_W - labelWidth) * 0.5f, 150f, labelWidth,
                    TypeRole.BODY.lineHeight());
            content.addChild(emptyLabel);
        }
    }

    private void onCard(DefView def, InstView instance) {
        if (instance != null) {
            close();
            screen.showDefinition(def.id(), instance.instanceId());
            return;
        }
        screen.openUnlock(def);
    }

    private static void place(dev.hiore.components.OreWidget widget, float x, float y, float w,
                              float h) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE)
                .left(x).top(y).width(w).height(h);
    }

    /**
     * Scrollbar indicator + paging hit area. The visible cards stay on a fixed pixel grid so their
     * PIP previews never leave their 100×100 frames.
     */
    private static final class ListChrome extends GarageWidget {
        private int page;
        private int pages = 1;
        private Runnable onPageChanged;

        private ListChrome(ComponentContext context) {
            super(context);
            style().position(LayoutStyle.Position.ABSOLUTE)
                    .left(0f).top(0f).width(MODAL_W).height(MODAL_H - 20f);
        }

        void setOnPageChanged(Runnable onPageChanged) {
            this.onPageChanged = onPageChanged;
        }

        int pageIndex() {
            return page;
        }

        void setPage(int page) {
            this.page = page;
        }

        int pageCount() {
            return pages;
        }

        void setPages(int pages) {
            this.pages = Math.max(1, pages);
        }

        @Override
        public boolean contains(float x, float y) {
            return x >= bounds().x() + 628f && x < bounds().right()
                    && y >= bounds().y() && y < bounds().bottom();
        }

        @Override
        public boolean pointerDown(float x, float y) {
            if (!contains(x, y)) {
                return false;
            }
            page = (page + 1) % pages;
            if (onPageChanged != null) {
                onPageChanged.run();
            }
            return true;
        }

        @Override
        public void renderBackground(IRenderContext ctx) {
            // Leave the modal's 1px right border at x=639 untouched (track occupies 634..638).
            float x = bounds().x() + 634f;
            float y = bounds().y() + 1f;
            float height = bounds().height() - 2f;
            rect(ctx, x, y, 4f, height, 0xFF141415);
            if (pages <= 1) {
                return;
            }
            float thumbHeight = Math.max(24f, height / pages);
            float travel = Math.max(1f, height - thumbHeight);
            float thumbY = y + travel * page / (pages - 1f);
            rect(ctx, x, thumbY, 4f, thumbHeight, 0xFFCCCCCC);
            text(ctx, (page + 1) + "/" + pages, x - 16f, y + height - 11f, TypeRole.CAPTION,
                    MUTED);
        }
    }

    /** Empty search hint; it never captures input and disappears as soon as text is typed. */
    private static final class SearchHint extends GarageWidget {
        private final OreTextField field;

        private SearchHint(ComponentContext context, OreTextField field) {
            super(context);
            this.field = field;
        }

        @Override
        public boolean contains(float x, float y) {
            return false;
        }

        @Override
        public void renderForeground(IRenderContext ctx) {
            if (field.text() == null || !field.text().isEmpty()) {
                return;
            }
            text(ctx, GarageTexts.tr("flymetothemcoo.gui.search_placeholder", "搜索载具..."),
                    bounds().x(), bounds().y(), TypeRole.CAPTION, 0xFF7A7D82);
        }
    }
}