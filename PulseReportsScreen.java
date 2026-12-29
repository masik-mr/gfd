package com.pulsereports.gui;

import com.pulsereports.PulseReportsClient;
import com.pulsereports.PulseReportsClient.ReportItem;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class PulseReportsScreen extends Screen {

    // Цветовая палитра по референсу Pulse Visuals
    private static final int BG_WINDOW     = 0xF2101218;
    private static final int BG_TOPBAR     = 0xFF141720;
    private static final int BG_CARD       = 0xFF161922;
    private static final int BG_CARD_HOVER = 0xFF1D212D;
    private static final int BORDER_SUBTLE = 0xFF222634;
    private static final int DIVIDER_COLOR = 0xFF282D3C;

    private static final int TEXT_ACTIVE   = 0xFFF3F4F6;
    private static final int TEXT_MUTED    = 0xFF687082;
    private static final int ACCENT_BLUE   = 0xFF5FA8F5;
    private static final int ACCENT_ORANGE = 0xFFE87A4A;
    private static final int TOGGLE_OFF_BG = 0xFF2B303E;
    private static final int KNOB_OFF      = 0xFF525A6D;
    private static final int KNOB_ON       = 0xFF0F172A;

    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm");

    private enum Tab { REPORTS, ACTIONS, SETTINGS }

    private Tab currentTab = Tab.REPORTS;
    private ReportItem expandedReport = null;
    private String searchQuery = "";
    private boolean searching = false;

    private int winX, winY, winW, winH;
    private int scrollOffset = 0;

    public PulseReportsScreen() {
        super(Text.literal("PulseReports"));
    }

    @Override
    protected void init() {
        winW = Math.min(620, this.width - 40);
        winH = Math.min(360, this.height - 40);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Полупрозрачное затемнение фона
        ctx.fill(0, 0, this.width, this.height, 0x88080A0E);

        // Основное окно
        fillRounded(ctx, winX, winY, winW, winH, BG_WINDOW);
        drawBorder(ctx, winX, winY, winW, winH, BORDER_SUBTLE);

        // Верхняя панель навигации
        int topH = 38;
        ctx.fill(winX + 1, winY + 1, winX + winW - 1, winY + topH, BG_TOPBAR);
        ctx.fill(winX + 1, winY + topH, winX + winW - 1, winY + topH + 1, BORDER_SUBTLE);

        // Логотип-пульс слева
        drawPulseLogo(ctx, winX + 18, winY + 19, ACCENT_BLUE);

        // Вкладки: Reports | Actions | Settings
        int tabX = winX + 46;
        tabX = drawTab(ctx, "Reports", Tab.REPORTS, tabX, winY + 14, mouseX, mouseY);
        ctx.fill(tabX + 6, winY + 15, tabX + 7, winY + 23, DIVIDER_COLOR);
        tabX += 16;
        tabX = drawTab(ctx, "Actions", Tab.ACTIONS, tabX, winY + 14, mouseX, mouseY);
        ctx.fill(tabX + 6, winY + 15, tabX + 7, winY + 23, DIVIDER_COLOR);
        tabX += 16;
        drawTab(ctx, "Settings", Tab.SETTINGS, tabX, winY + 14, mouseX, mouseY);

        // Правые иконки в шапке
        int iconRight = winX + winW - 22;
        ctx.drawCenteredTextWithShadow(textRenderer, "✕", iconRight, winY + 15,
                isHovered(mouseX, mouseY, iconRight - 8, winY + 10, 16, 18) ? TEXT_ACTIVE : TEXT_MUTED);
        int searchX = iconRight - 26;
        ctx.drawCenteredTextWithShadow(textRenderer, "⌕", searchX, winY + 15,
                searching || isHovered(mouseX, mouseY, searchX - 8, winY + 10, 16, 18) ? ACCENT_BLUE : TEXT_MUTED);
        int syncX = searchX - 26;
        ctx.drawCenteredTextWithShadow(textRenderer, "↻", syncX, winY + 15,
                isHovered(mouseX, mouseY, syncX - 8, winY + 10, 16, 18) ? TEXT_ACTIVE : TEXT_MUTED);
        int testX = syncX - 26;
        ctx.drawCenteredTextWithShadow(textRenderer, "✦", testX, winY + 15,
                isHovered(mouseX, mouseY, testX - 8, winY + 10, 16, 18) ? ACCENT_ORANGE : TEXT_MUTED);

        // Строка поиска при активном поиске
        int contentTop = winY + topH + 14;
        if (searching) {
            ctx.fill(winX + 16, contentTop, winX + winW - 16, contentTop + 20, BG_CARD);
            drawBorder(ctx, winX + 16, contentTop, winW - 32, 20, ACCENT_BLUE);
            String shown = searchQuery.isEmpty() ? "Введите ник или причину..." : searchQuery;
            ctx.drawTextWithShadow(textRenderer, shown, winX + 24, contentTop + 6,
                    searchQuery.isEmpty() ? TEXT_MUTED : TEXT_ACTIVE);
            contentTop += 28;
        }

        // Контент текущей вкладки
        if (currentTab == Tab.REPORTS) {
            renderReportsGrid(ctx, contentTop, mouseX, mouseY);
        } else if (currentTab == Tab.ACTIONS) {
            renderActionsGrid(ctx, contentTop, mouseX, mouseY);
        } else {
            renderSettingsGrid(ctx, contentTop, mouseX, mouseY);
        }

        // Модальное меню действий по кнопке •••
        if (expandedReport != null) {
            renderActionModal(ctx, expandedReport, mouseX, mouseY);
        }
    }

    private void renderReportsGrid(DrawContext ctx, int startY, int mouseX, int mouseY) {
        List<ReportItem> list = getFilteredReports();
        if (list.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                    "Активных репортов нет (нажмите ✦ сверху для теста)",
                    winX + winW / 2, winY + winH / 2, TEXT_MUTED);
            return;
        }

        int pad = 16;
        int gapX = 12;
        int gapY = 10;
        int cardW = (winW - pad * 2 - gapX) / 2;
        int cardH = 38;

        for (int i = 0; i < list.size(); i++) {
            int col = i % 2;
            int row = i / 2;
            int cx = winX + pad + col * (cardW + gapX);
            int cy = startY + row * (cardH + gapY) - scrollOffset;

            if (cy + cardH < startY || cy > winY + winH - 10) continue;

            ReportItem item = list.get(i);
            boolean hov = expandedReport == null && isHovered(mouseX, mouseY, cx, cy, cardW, cardH);

            fillRounded(ctx, cx, cy, cardW, cardH, hov ? BG_CARD_HOVER : BG_CARD);
            drawBorder(ctx, cx, cy, cardW, cardH, 0xFF1F2330);

            int textColor = item.active ? TEXT_ACTIVE : TEXT_MUTED;
            ctx.drawTextWithShadow(textRenderer, item.target, cx + 14, cy + (PulseReportsClient.showReasonInCard ? 9 : 15), textColor);
            if (PulseReportsClient.showReasonInCard) {
                String sub = item.reason.length() > 24 ? item.reason.substring(0, 24) + "…" : item.reason;
                ctx.drawTextWithShadow(textRenderer, sub + " · " + TIME_FMT.format(new Date(item.createdAt)),
                        cx + 14, cy + 21, TEXT_MUTED);
            }

            // Кнопка •••
            int dotsX = cx + cardW - 60;
            boolean dotsHov = expandedReport == null && isHovered(mouseX, mouseY, dotsX - 4, cy + 8, 22, 22);
            ctx.drawTextWithShadow(textRenderer, "•••", dotsX, cy + 15, dotsHov ? ACCENT_BLUE : TEXT_MUTED);

            // Переключатель ON/OFF
            drawToggle(ctx, cx + cardW - 36, cy + 12, item.active);
        }
    }

    private void renderActionsGrid(DrawContext ctx, int startY, int mouseX, int mouseY) {
        String[][] items = {
                {"Open /reports", "Открыть серверное меню"},
                {"Auto Capture", "Перехват репортов из чата"},
                {"Clear Handled", "Удалить обработанные"},
                {"Add Test Reports", "Добавить демо-список"}
        };
        boolean[] states = {
                false,
                PulseReportsClient.autoCapture,
                false,
                false
        };
        drawCardGrid(ctx, startY, items, states, mouseX, mouseY);
    }

    private void renderSettingsGrid(DrawContext ctx, int startY, int mouseX, int mouseY) {
        String[][] items = {
                {"Sound Alerts", "Звук при новом репорте"},
                {"Show Reason", "Причина прямо в карточке"},
                {"Hide Handled", "Скрывать закрытые репорты"},
                {"Auto Close Menu", "Закрывать меню после бана"}
        };
        boolean[] states = {
                PulseReportsClient.soundAlert,
                PulseReportsClient.showReasonInCard,
                PulseReportsClient.hideHandled,
                PulseReportsClient.autoCloseOnPunish
        };
        drawCardGrid(ctx, startY, items, states, mouseX, mouseY);
    }

    private void drawCardGrid(DrawContext ctx, int startY, String[][] items, boolean[] states, int mouseX, int mouseY) {
        int pad = 16;
        int gapX = 12;
        int gapY = 10;
        int cardW = (winW - pad * 2 - gapX) / 2;
        int cardH = 38;

        for (int i = 0; i < items.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int cx = winX + pad + col * (cardW + gapX);
            int cy = startY + row * (cardH + gapY);
            boolean hov = isHovered(mouseX, mouseY, cx, cy, cardW, cardH);

            fillRounded(ctx, cx, cy, cardW, cardH, hov ? BG_CARD_HOVER : BG_CARD);
            drawBorder(ctx, cx, cy, cardW, cardH, 0xFF1F2330);

            ctx.drawTextWithShadow(textRenderer, items[i][0], cx + 14, cy + 9, states[i] ? TEXT_ACTIVE : TEXT_MUTED);
            ctx.drawTextWithShadow(textRenderer, items[i][1], cx + 14, cy + 21, TEXT_MUTED);
            drawToggle(ctx, cx + cardW - 36, cy + 12, states[i]);
        }
    }

    private void renderActionModal(DrawContext ctx, ReportItem r, int mouseX, int mouseY) {
        ctx.fill(winX, winY, winX + winW, winY + winH, 0xAA0A0C12);
        int mw = 280;
        int mh = 188;
        int mx = winX + (winW - mw) / 2;
        int my = winY + (winH - mh) / 2;

        fillRounded(ctx, mx, my, mw, mh, BG_TOPBAR);
        drawBorder(ctx, mx, my, mw, mh, ACCENT_BLUE);

        ctx.drawTextWithShadow(textRenderer, r.target, mx + 14, my + 12, TEXT_ACTIVE);
        ctx.drawTextWithShadow(textRenderer, "От: " + r.reporter, mx + 14, my + 26, TEXT_MUTED);
        ctx.drawTextWithShadow(textRenderer, "Причина: " + r.reason, mx + 14, my + 39, ACCENT_BLUE);

        String[] labels = {"TP к игроку", "Mute 30m", "Kick", "Ban 1d", "Ban 7d", "Закрыть"};
        int bw = (mw - 38) / 2;
        int bh = 24;
        for (int i = 0; i < labels.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int bx = mx + 14 + col * (bw + 10);
            int by = my + 60 + row * (bh + 8);
            boolean hov = isHovered(mouseX, mouseY, bx, by, bw, bh);
            int bg = hov ? (i >= 3 && i <= 4 ? 0xFF3E1F24 : 0xFF232838) : BG_CARD;
            fillRounded(ctx, bx, by, bw, bh, bg);
            drawBorder(ctx, bx, by, bw, bh, hov ? ACCENT_BLUE : BORDER_SUBTLE);
            ctx.drawCenteredTextWithShadow(textRenderer, labels[i], bx + bw / 2, by + 8, TEXT_ACTIVE);
        }

        ctx.drawCenteredTextWithShadow(textRenderer, "Нажмите вне окна чтобы закрыть", mx + mw / 2, my + mh - 18, TEXT_MUTED);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        int mx = (int) click.x();
        int my = (int) click.y();
        int button = click.button();

        // Обработка модального окна действий
        if (expandedReport != null) {
            int mw = 280;
            int mh = 188;
            int bx0 = winX + (winW - mw) / 2;
            int by0 = winY + (winH - mh) / 2;
            if (!isHovered(mx, my, bx0, by0, mw, mh)) {
                expandedReport = null;
                return true;
            }
            int bw = (mw - 38) / 2;
            int bh = 24;
            for (int i = 0; i < 6; i++) {
                int col = i % 2;
                int row = i / 2;
                int bx = bx0 + 14 + col * (bw + 10);
                int by = by0 + 60 + row * (bh + 8);
                if (isHovered(mx, my, bx, by, bw, bh)) {
                    executeReportAction(expandedReport, i);
                    return true;
                }
            }
            return true;
        }

        // Вкладки в шапке
        int tabX = winX + 46;
        int rw = textRenderer.getWidth("Reports");
        if (isHovered(mx, my, tabX, winY + 8, rw, 22)) {
            currentTab = Tab.REPORTS;
            scrollOffset = 0;
            return true;
        }
        tabX += rw + 16;
        int aw = textRenderer.getWidth("Actions");
        if (isHovered(mx, my, tabX, winY + 8, aw, 22)) {
            currentTab = Tab.ACTIONS;
            return true;
        }
        tabX += aw + 16;
        int sw = textRenderer.getWidth("Settings");
        if (isHovered(mx, my, tabX, winY + 8, sw, 22)) {
            currentTab = Tab.SETTINGS;
            return true;
        }

        // Правые иконки
        int iconRight = winX + winW - 22;
        if (isHovered(mx, my, iconRight - 8, winY + 10, 16, 18)) {
            this.close();
            return true;
        }
        int searchX = iconRight - 26;
        if (isHovered(mx, my, searchX - 8, winY + 10, 16, 18)) {
            searching = !searching;
            if (!searching) searchQuery = "";
            return true;
        }
        int syncX = searchX - 26;
        if (isHovered(mx, my, syncX - 8, winY + 10, 16, 18)) {
            PulseReportsClient.sendServerCommand("reports");
            this.close();
            return true;
        }
        int testX = syncX - 26;
        if (isHovered(mx, my, testX - 8, winY + 10, 16, 18)) {
            PulseReportsClient.addReport("Cheater_" + (int) (Math.random() * 99), "Mod", "KillAura / Reach");
            return true;
        }

        int contentTop = winY + 38 + 14 + (searching ? 28 : 0);
        int pad = 16;
        int gapX = 12;
        int gapY = 10;
        int cardW = (winW - pad * 2 - gapX) / 2;
        int cardH = 38;

        if (currentTab == Tab.REPORTS) {
            List<ReportItem> list = getFilteredReports();
            for (int i = 0; i < list.size(); i++) {
                int col = i % 2;
                int row = i / 2;
                int cx = winX + pad + col * (cardW + gapX);
                int cy = contentTop + row * (cardH + gapY) - scrollOffset;
                if (isHovered(mx, my, cx, cy, cardW, cardH)) {
                    ReportItem item = list.get(i);
                    int dotsX = cx + cardW - 60;
                    if (isHovered(mx, my, dotsX - 6, cy + 4, 24, 30) || button == 1) {
                        expandedReport = item;
                    } else {
                        item.active = !item.active;
                    }
                    return true;
                }
            }
        } else if (currentTab == Tab.ACTIONS) {
            for (int i = 0; i < 4; i++) {
                int col = i % 2;
                int row = i / 2;
                int cx = winX + pad + col * (cardW + gapX);
                int cy = contentTop + row * (cardH + gapY);
                if (isHovered(mx, my, cx, cy, cardW, cardH)) {
                    switch (i) {
                        case 0 -> { PulseReportsClient.sendServerCommand("reports"); this.close(); }
                        case 1 -> PulseReportsClient.autoCapture = !PulseReportsClient.autoCapture;
                        case 2 -> PulseReportsClient.REPORTS.removeIf(r -> !r.active);
                        case 3 -> {
                            PulseReportsClient.addReport("PlayerOne", "Alex", "Читы / Fly");
                            PulseReportsClient.addReport("MinerPro", "Steve", "Оскорбление");
                            currentTab = Tab.REPORTS;
                        }
                    }
                    return true;
                }
            }
        } else if (currentTab == Tab.SETTINGS) {
            for (int i = 0; i < 4; i++) {
                int col = i % 2;
                int row = i / 2;
                int cx = winX + pad + col * (cardW + gapX);
                int cy = contentTop + row * (cardH + gapY);
                if (isHovered(mx, my, cx, cy, cardW, cardH)) {
                    switch (i) {
                        case 0 -> PulseReportsClient.soundAlert = !PulseReportsClient.soundAlert;
                        case 1 -> PulseReportsClient.showReasonInCard = !PulseReportsClient.showReasonInCard;
                        case 2 -> PulseReportsClient.hideHandled = !PulseReportsClient.hideHandled;
                        case 3 -> PulseReportsClient.autoCloseOnPunish = !PulseReportsClient.autoCloseOnPunish;
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (currentTab == Tab.REPORTS) {
            scrollOffset = Math.max(0, scrollOffset - (int) (verticalAmount * 20));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (searching && input.codepoint() >= 32) {
            searchQuery += new String(Character.toChars(input.codepoint()));
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (searching && input.key() == 259 && !searchQuery.isEmpty()) { // Backspace
            searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
            return true;
        }
        return super.keyPressed(input);
    }

    private void executeReportAction(ReportItem r, int index) {
        switch (index) {
            case 0 -> PulseReportsClient.sendServerCommand("tp " + r.target);
            case 1 -> PulseReportsClient.sendServerCommand("mute " + r.target + " 30m " + r.reason);
            case 2 -> PulseReportsClient.sendServerCommand("kick " + r.target + " " + r.reason);
            case 3 -> PulseReportsClient.sendServerCommand("tempban " + r.target + " 1d " + r.reason);
            case 4 -> PulseReportsClient.sendServerCommand("tempban " + r.target + " 7d " + r.reason);
            case 5 -> r.active = false;
        }
        if (index >= 1) r.active = false;
        expandedReport = null;
        if (index >= 0 && index <= 4 && PulseReportsClient.autoCloseOnPunish) {
            this.close();
        }
    }

    private List<ReportItem> getFilteredReports() {
        String q = searchQuery.toLowerCase(Locale.ROOT);
        return PulseReportsClient.REPORTS.stream()
                .filter(r -> !PulseReportsClient.hideHandled || r.active)
                .filter(r -> q.isEmpty()
                        || r.target.toLowerCase(Locale.ROOT).contains(q)
                        || r.reason.toLowerCase(Locale.ROOT).contains(q)
                        || r.reporter.toLowerCase(Locale.ROOT).contains(q))
                .collect(Collectors.toList());
    }

    private int drawTab(DrawContext ctx, String label, Tab tab, int x, int y, int mouseX, int mouseY) {
        int w = textRenderer.getWidth(label);
        boolean active = currentTab == tab;
        boolean hov = isHovered(mouseX, mouseY, x, y - 4, w, 18);
        ctx.drawTextWithShadow(textRenderer, label, x, y, active ? TEXT_ACTIVE : (hov ? 0xFFB0B7C6 : TEXT_MUTED));
        return x + w;
    }

    private void drawToggle(DrawContext ctx, int x, int y, boolean on) {
        int w = 24;
        int h = 13;
        fillRounded(ctx, x, y, w, h, on ? ACCENT_BLUE : TOGGLE_OFF_BG);
        int knobX = on ? x + w - 10 : x + 2;
        ctx.fill(knobX, y + 2, knobX + 8, y + h - 2, on ? KNOB_ON : KNOB_OFF);
    }

    private void drawPulseLogo(DrawContext ctx, int cx, int cy, int color) {
        ctx.fill(cx - 8, cy, cx - 4, cy + 1, color);
        ctx.fill(cx - 4, cy - 5, cx - 3, cy + 1, color);
        ctx.fill(cx - 3, cy - 5, cx - 2, cy + 6, color);
        ctx.fill(cx - 2, cy, cx + 1, cy + 1, color);
        ctx.fill(cx + 1, cy - 3, cx + 2, cy + 1, color);
        ctx.fill(cx + 2, cy, cx + 6, cy + 1, color);
    }

    private void fillRounded(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 2, y, x + w - 2, y + h, color);
        ctx.fill(x, y + 2, x + w, y + h - 2, color);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
    }

    private void drawBorder(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 2, y, x + w - 2, y + 1, color);
        ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
        ctx.fill(x, y + 2, x + 1, y + h - 2, color);
        ctx.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
    }

    private boolean isHovered(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
