package com.bjhelper;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Dark transparent tabbed menu. Drawn by hand; mouse clicks/drags are polled from GLFW. */
public class BJScreen extends Screen {

    private static final String[] VALUES = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "X"};
    private static final String[] TABS = {"GENERAL", "STYLE", "COLORS", "CARDS"};
    private static final int[] PALETTE = {
            0x000000, 0x1B1B1B, 0x0B1B3A, 0x2A0A4A, 0x4A0A0A, 0x0A3A1A, 0xFFFFFF, 0xFF5555,
            0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xFF66CC, 0xAA66FF, 0x00FFAA};
    private static final int W = 360, H = 214;
    private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, GREEN = 0xFF55FF55;
    private static int tab = 0;

    private final String frameHash, heldHash;
    private boolean useHeld;
    private TextFieldWidget field;
    private boolean wasDown = true, click;
    private int listening = 0; // 0 none, 1 menu key, 2 table key
    private int drag = 0, gx, gy; // 1 you, 2 host, 3 menu
    private String flash = "";
    private long flashUntil;
    private int ox, oy;

    public BJScreen() {
        super(Text.literal("BJ Helper"));
        frameHash = BJHelper.frameHash();
        heldHash = BJHelper.heldHash();
        useHeld = frameHash == null && heldHash != null;
    }

    @Override
    protected void init() {
        field = new TextFieldWidget(textRenderer, 0, 0, 100, 16, Text.literal(""));
        field.setMaxLength(3);
        field.setPlaceholder(Text.literal("type: 10"));
        addDrawableChild(field);
    }

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        // intentionally empty: no blur, no dark overlay -> fully transparent
    }

    @Override
    public boolean shouldPause() { return false; }

    // ------------------------------------------------------------ helpers
    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return w > 0 && mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private static boolean in(int mx, int my, int[] r) { return in(mx, my, r[0], r[1], r[2], r[3]); }
    private int acc() { return BJHelper.argb(255, BJHelper.colAccent); }
    private int accA(int a) { return BJHelper.argb(a, BJHelper.colAccent); }
    private String target() { return useHeld ? heldHash : frameHash; }
    private void say(String s) { flash = s; flashUntil = System.currentTimeMillis() + 2500; }

    private void teach(String v) {
        String t = target();
        if (t == null) { say("No map targeted"); return; }
        BJHelper.CARDS.put(t, v);
        BJHelper.save();
        say("Saved: " + (v.equals("X") ? "Skip" : v));
    }

    private boolean btn(DrawContext c, int mx, int my, int x, int y, int w, int h, String label, int color) {
        boolean hover = in(mx, my, x, y, w, h);
        BJHelper.panel(c, x, y, w, h, hover ? 0xD0282828 : 0xC0101010);
        if (hover) BJHelper.outline(c, x, y, w, h, accA(0xB0));
        c.drawCenteredTextWithShadow(textRenderer, Text.literal(label), x + w / 2, y + (h - 8) / 2 + 1, color);
        return hover && click;
    }

    private boolean toggle(DrawContext c, int mx, int my, int x, int y, int w, String label, boolean on) {
        boolean hover = in(mx, my, x, y, w, 18);
        BJHelper.panel(c, x, y, w, 18, hover ? 0xD0282828 : 0xC0101010);
        if (hover) BJHelper.outline(c, x, y, w, 18, accA(0xB0));
        c.drawTextWithShadow(textRenderer, label, x + 7, y + 5, WHITE);
        int sx = x + w - 32, sy = y + 4;
        BJHelper.panel(c, sx, sy, 24, 10, on ? acc() : 0xFF3A3A3A);
        int kx = on ? sx + 14 : sx + 2;
        c.fill(kx, sy + 2, kx + 8, sy + 8, WHITE);
        return hover && click;
    }

    /** returns -1 / 0 / +1 */
    private int stepper(DrawContext c, int mx, int my, int x, int y, String label, String value) {
        c.drawTextWithShadow(textRenderer, label, x + 4, y + 5, GRAY);
        int r = 0;
        if (btn(c, mx, my, x + 82, y, 18, 18, "-", WHITE)) r = -1;
        BJHelper.panel(c, x + 102, y, 38, 18, 0xC0101010);
        c.drawCenteredTextWithShadow(textRenderer, Text.literal(value), x + 121, y + 5, WHITE);
        if (btn(c, mx, my, x + 142, y, 18, 18, "+", WHITE)) r = 1;
        return r;
    }

    private int swatchRow(DrawContext c, int mx, int my, int x, int y, int current) {
        int picked = -1;
        for (int i = 0; i < PALETTE.length; i++) {
            int sx = x + i * 21;
            boolean hover = in(mx, my, sx, y, 18, 12);
            boolean sel = (PALETTE[i] & 0xFFFFFF) == (current & 0xFFFFFF);
            c.fill(sx, y, sx + 18, y + 12, 0xFF000000 | PALETTE[i]);
            BJHelper.outline(c, sx - 1, y - 1, 20, 14, sel ? WHITE : hover ? 0xCCFFFFFF : 0x55FFFFFF);
            if (hover && click) picked = PALETTE[i];
        }
        return picked;
    }

    // ------------------------------------------------------------ render
    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long handle = client.getWindow().getHandle();
        boolean down = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        click = down && !wasDown;
        wasDown = down;

        // menu position (draggable)
        int defOx = (width - W) / 2, defOy = Math.max(2, Math.min(60, height - H - 2));
        ox = BJHelper.clamp(defOx + BJHelper.menuDx, 0, Math.max(0, width - W));
        oy = BJHelper.clamp(defOy + BJHelper.menuDy, 0, Math.max(0, height - H));

        // start dragging: menu header, or the YOU / HOST panels
        if (click) {
            if (in(mx, my, ox, oy, W, H)) {
                if (my < oy + 24 && !in(mx, my, ox + W - 22, oy + 5, 16, 14)) {
                    drag = 3; gx = mx - ox; gy = my - oy; click = false;
                }
            } else if (in(mx, my, BJHelper.hostRect)) {
                drag = 2; gx = mx - BJHelper.hostRect[0]; gy = my - BJHelper.hostRect[1]; click = false;
            } else if (in(mx, my, BJHelper.youRect)) {
                drag = 1; gx = mx - BJHelper.youRect[0]; gy = my - BJHelper.youRect[1]; click = false;
            }
        }
        if (drag != 0) {
            if (down) {
                if (drag == 3) {
                    ox = BJHelper.clamp(mx - gx, 0, Math.max(0, width - W));
                    oy = BJHelper.clamp(my - gy, 0, Math.max(0, height - H));
                    BJHelper.menuDx = ox - defOx;
                    BJHelper.menuDy = oy - defOy;
                } else {
                    int[] r = drag == 1 ? BJHelper.youRect : BJHelper.hostRect;
                    int nx = BJHelper.clamp(mx - gx, 0, Math.max(0, width - r[2]));
                    int ny = BJHelper.clamp(my - gy, 0, Math.max(0, height - r[3]));
                    int dx = nx + r[2] / 2 - width / 2;
                    if (drag == 1) { BJHelper.movedYou = true; BJHelper.youDx = dx; BJHelper.youY = ny; }
                    else { BJHelper.movedHost = true; BJHelper.hostDx = dx; BJHelper.hostY = ny; }
                }
            } else { drag = 0; BJHelper.save(); }
        }

        // key capture for rebinding
        if (listening != 0) {
            field.setFocused(false);
            for (int k = 32; k <= 348; k++) {
                if (GLFW.glfwGetKey(handle, k) == GLFW.GLFW_PRESS) {
                    if (k != GLFW.GLFW_KEY_ESCAPE) {
                        if (listening == 1) BJHelper.keyOpen = k; else BJHelper.keyTable = k;
                        BJHelper.save();
                    }
                    listening = 0;
                    break;
                }
            }
        }

        // ---- credit badge (top right of the screen)
        String credit = "Made By o20";
        int bw = textRenderer.getWidth(credit) + 16, bx = width - bw - 6;
        BJHelper.panel(c, bx, 6, bw, 16, 0xB8000000);
        BJHelper.outline(c, bx, 6, bw, 16, accA(0x90));
        c.drawTextWithShadow(textRenderer, credit, bx + 8, 10, acc());

        // ---- window
        BJHelper.panel(c, ox, oy, W, H, 0xB8000000);
        BJHelper.outline(c, ox, oy, W, H, accA(0x60));
        BJHelper.textL(c, textRenderer, "BJ", ox + 12, oy + 7, 1.25f, acc());
        BJHelper.textL(c, textRenderer, "HELPER", ox + 12 + textRenderer.getWidth("BJ") * 1.25f + 4, oy + 7, 1.25f, WHITE);
        c.fill(ox + 8, oy + 24, ox + W - 8, oy + 25, accA(0x70));
        if (btn(c, mx, my, ox + W - 22, oy + 5, 16, 14, "x", 0xFFFF5555)) close();

        // ---- tabs
        for (int i = 0; i < TABS.length; i++) {
            int tx = ox + 12 + i * 88, ty = oy + 30;
            boolean hover = in(mx, my, tx, ty, 84, 18), sel = tab == i;
            BJHelper.panel(c, tx, ty, 84, 18, sel ? accA(0x40) : hover ? 0x90282828 : 0x80101010);
            if (sel) c.fill(tx + 6, ty + 16, tx + 78, ty + 18, acc());
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(TABS[i]), tx + 42, ty + 5, sel ? acc() : GRAY);
            if (hover && click && !sel) { tab = i; click = false; field.setFocused(false); }
        }

        int x1 = ox + 12, x2 = ox + 185, y = oy + 54;
        field.visible = tab == 3;
        field.active = tab == 3;

        if (tab == 0) {
            if (toggle(c, mx, my, x1, y, 163, "Counter", BJHelper.enabled)) { BJHelper.enabled = !BJHelper.enabled; BJHelper.save(); }
            if (toggle(c, mx, my, x2, y, 163, "Split YOU / HOST", BJHelper.split)) { BJHelper.split = !BJHelper.split; BJHelper.save(); }
            y += 22;
            if (btn(c, mx, my, x1, y, 163, 18, "Host is on my: " + (BJHelper.hostRight ? "RIGHT" : "LEFT"), WHITE)) {
                BJHelper.hostRight = !BJHelper.hostRight; BJHelper.save();
            }
            if (toggle(c, mx, my, x2, y, 163, "Held maps = mine", BJHelper.useHand)) { BJHelper.useHand = !BJHelper.useHand; BJHelper.save(); }
            y += 22;
            if (toggle(c, mx, my, x1, y, 163, "Win / Lose text", BJHelper.verdict)) { BJHelper.verdict = !BJHelper.verdict; BJHelper.save(); }
            if (toggle(c, mx, my, x2, y, 163, "Show card list", BJHelper.showCards)) { BJHelper.showCards = !BJHelper.showCards; BJHelper.save(); }
            y += 22;
            String k1 = listening == 1 ? "press a key..." : BJHelper.keyName(BJHelper.keyOpen);
            String k2 = listening == 2 ? "press a key..." : BJHelper.keyName(BJHelper.keyTable);
            if (btn(c, mx, my, x1, y, 163, 18, "Menu key: " + k1, listening == 1 ? 0xFFFFFF55 : WHITE)) listening = 1;
            if (btn(c, mx, my, x2, y, 163, 18, "Table key: " + k2, listening == 2 ? 0xFFFFFF55 : WHITE)) listening = 2;
            y += 22;
            int r = stepper(c, mx, my, x1, y, "Range", String.valueOf(BJHelper.radius));
            if (r != 0) { BJHelper.radius = BJHelper.clamp(BJHelper.radius + r, 3, 24); BJHelper.save(); }
            if (btn(c, mx, my, x2, y, 163, 18, "Reset panel positions", WHITE)) {
                BJHelper.movedYou = false; BJHelper.movedHost = false; BJHelper.save(); say("Positions reset");
            }
            y += 22;
            if (btn(c, mx, my, x1, y, 336, 18, "Set table here  (look at the lever first)", WHITE)) {
                BJHelper.setTable(client); say("Table saved");
            }
        } else if (tab == 1) {
            int r = stepper(c, mx, my, x1, y, "Size", String.format("%.2f", BJHelper.uiScale));
            if (r != 0) { BJHelper.uiScale = Math.max(0.5f, Math.min(2f, BJHelper.uiScale + r * 0.25f)); BJHelper.save(); }
            r = stepper(c, mx, my, x2, y, "Opacity", BJHelper.opacity + "%");
            if (r != 0) { BJHelper.opacity = BJHelper.clamp(BJHelper.opacity + r * 10, 10, 100); BJHelper.save(); }
            y += 22;
            r = stepper(c, mx, my, x1, y, "Top gap", String.valueOf(BJHelper.topOffset));
            if (r != 0) { BJHelper.topOffset = BJHelper.clamp(BJHelper.topOffset + r * 4, 0, 120); BJHelper.save(); }
            if (toggle(c, mx, my, x2, y, 163, "Panel border", BJHelper.border)) { BJHelper.border = !BJHelper.border; BJHelper.save(); }
            y += 22;
            if (toggle(c, mx, my, x1, y, 163, "Text shadow", BJHelper.shadow)) { BJHelper.shadow = !BJHelper.shadow; BJHelper.save(); }
            if (btn(c, mx, my, x2, y, 163, 18, "Reset panel positions", WHITE)) {
                BJHelper.movedYou = false; BJHelper.movedHost = false; BJHelper.save(); say("Positions reset");
            }
            y += 30;
            c.drawTextWithShadow(textRenderer, "Drag the YOU / HOST panels with the mouse", x1 + 4, y, GRAY);
            c.drawTextWithShadow(textRenderer, "while this menu is open. Each one moves alone.", x1 + 4, y + 12, GRAY);
        } else if (tab == 2) {
            c.drawTextWithShadow(textRenderer, "Panel color", x1 + 2, y, GRAY);
            int p = swatchRow(c, mx, my, x1 + 2, y + 12, BJHelper.colBg);
            if (p >= 0) { BJHelper.colBg = p; BJHelper.save(); }
            y += 34;
            c.drawTextWithShadow(textRenderer, "Number color", x1 + 2, y, GRAY);
            p = swatchRow(c, mx, my, x1 + 2, y + 12, BJHelper.colNum);
            if (p >= 0) { BJHelper.colNum = p; BJHelper.save(); }
            y += 34;
            c.drawTextWithShadow(textRenderer, "Accent color  (labels, border, menu)", x1 + 2, y, GRAY);
            p = swatchRow(c, mx, my, x1 + 2, y + 12, BJHelper.colAccent);
            if (p >= 0) { BJHelper.colAccent = p; BJHelper.save(); }
            y += 36;
            if (btn(c, mx, my, x1, y, 163, 18, "Reset colors", WHITE)) {
                BJHelper.colBg = 0x000000; BJHelper.colNum = 0xFFFFFF; BJHelper.colAccent = 0x55FFFF; BJHelper.save();
            }
        } else {
            String t = target();
            String status;
            if (t == null) status = "No map found - hold one in your hand or look at a card frame";
            else {
                String known = BJHelper.CARDS.get(t);
                status = (useHeld ? "Held map" : "Framed map") + ": "
                        + (known == null ? "NOT learned" : known.equals("X") ? "Skip" : "= " + known);
            }
            c.drawTextWithShadow(textRenderer, status, x1 + 2, y, t == null ? 0xFFFFAA00 : WHITE);
            y += 14;
            field.setX(x1);
            field.setY(y);
            if (btn(c, mx, my, x1 + 104, y, 40, 16, "Save", GREEN)) {
                String v = BJHelper.norm(field.getText());
                if (v == null) say("Type A 2-10 J Q K"); else { teach(v); field.setText(""); }
            }
            if (btn(c, mx, my, x1 + 148, y, 84, 16, "Source: " + (useHeld ? "Held" : "Frame"), WHITE)) useHeld = !useHeld;
            if (btn(c, mx, my, x1 + 236, y, 44, 16, "Forget", WHITE)) {
                String tt = target();
                if (tt != null && BJHelper.CARDS.remove(tt) != null) { BJHelper.save(); say("Forgotten"); }
            }
            if (btn(c, mx, my, x1 + 284, y, 52, 16, "Reset all", 0xFFFF5555)) {
                BJHelper.CARDS.clear(); BJHelper.save(); say("All cards reset");
            }
            y += 24;
            for (int i = 0; i < VALUES.length; i++) {
                String v = VALUES[i];
                int bx = x1 + 2 + (i % 7) * 48, by = y + (i / 7) * 20;
                if (btn(c, mx, my, bx, by, 44, 16, v.equals("X") ? "Skip" : v, WHITE)) teach(v);
            }
            y += 44;
            c.drawTextWithShadow(textRenderer, "Skip = suit maps and the center picture", x1 + 2, y, GRAY);
        }

        // ---- footer
        BJHelper.textL(c, textRenderer, "Drag this header to move the menu  |  Esc closes", ox + 12, oy + H - 13, 0.8f, 0xFF777777);
        if (System.currentTimeMillis() < flashUntil)
            c.drawTextWithShadow(textRenderer, flash, ox + W - 12 - textRenderer.getWidth(flash), oy + H - 14, GREEN);

        super.render(c, mx, my, delta); // draws the text field on top (only visible on CARDS)
    }
}
