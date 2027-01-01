package com.mymod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.lwjgl.glfw.GLFW;

/**
 * Дополнительная система 3D-косметики Shadowl Visuals.
 * Работает локально на клиенте и не меняет игровые характеристики.
 */
public final class CosmeticStudio implements ClientModInitializer {
    private static final String[][] ITEMS = {
            {"Нет", "Кошачьи ушки", "Лисьи ушки", "Длинные рога", "Кристальные ушки"},
            {"Нет", "Маска неон", "Маска кибер", "Бандана", "Визор"},
            {"Нет", "Наплечники", "Парящие сферы", "Мини-дрон", "Кристальные наплечники"},
            {"Нет", "Звёздный ореол", "Орбитальные кольца", "Сердца", "Пиксельные звёзды"}
    };
    private static final int[] COLORS = {0xFF62E8FF, 0xFFB18CFF, 0xFFFF72C6, 0xFF7CFFB2};
    private static final int[] SELECTED = new int[ITEMS.length];
    private static KeyBinding openStudio;
    private static long lastSave;

    @Override
    public void onInitializeClient() {
        openStudio = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mymod.cosmetic_studio", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K,
                KeyBinding.Category.create(Identifier.of("mymod", "cosmetics"))));
        load();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openStudio.wasPressed()) {
                if (client.player != null) client.setScreen(new StudioScreen());
            }
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> renderCosmetics());
    }

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("shadowl-cosmetics.txt");
    }

    private static void load() {
        try {
            List<String> lines = Files.readAllLines(file());
            for (int i = 0; i < SELECTED.length && i < lines.size(); i++) {
                SELECTED[i] = Math.max(0, Math.min(ITEMS[i].length - 1, Integer.parseInt(lines.get(i))));
            }
        } catch (IOException | NumberFormatException ignored) {
            // Первый запуск: все дополнительные украшения выключены.
        }
    }

    private static void save() {
        List<String> lines = new ArrayList<>();
        for (int value : SELECTED) lines.add(Integer.toString(value));
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), lines);
        } catch (IOException ignored) {
        }
    }

    private static void line(Vec3d a, Vec3d b, int color) {
        GizmoDrawing.line(a, b, color, 3.2f);
    }

    private static Vec3d local(Vec3d origin, double yaw, double side, double up, double forward) {
        return origin.add(Math.cos(yaw) * side - Math.sin(yaw) * forward, up,
                Math.sin(yaw) * side + Math.cos(yaw) * forward);
    }

    private static void ring(Vec3d center, double radius, int color, double phase) {
        for (int i = 0; i < 32; i++) {
            double a = phase + Math.PI * 2 * i / 32.0;
            double b = phase + Math.PI * 2 * (i + 1) / 32.0;
            line(center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                    center.add(Math.cos(b) * radius, 0, Math.sin(b) * radius), color);
        }
    }

    private static void renderCosmetics() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null
                || client.options.getPerspective().isFirstPerson()) return;

        try {
            float tick = client.getRenderTickCounter().getTickProgress(false);
            Vec3d feet = client.player.getLerpedPos(tick);
            double yaw = Math.toRadians(client.player.bodyYaw);
            Vec3d head = feet.add(0, client.player.getHeight() - 0.02, 0);
            Vec3d chest = feet.add(0, client.player.getHeight() * 0.66, 0);
            double bob = Math.sin(System.currentTimeMillis() / 360.0) * 0.035;
            int accent = COLORS[(int) ((System.currentTimeMillis() / 1800) % COLORS.length)];

            int ears = SELECTED[0];
            for (int side = -1; side <= 1; side += 2) {
                Vec3d base = local(head, yaw, side * 0.19, 0.02, 0);
                if (ears == 1 || ears == 2) {
                    double height = ears == 1 ? 0.28 : 0.38;
                    Vec3d tip = local(head, yaw, side * 0.31, height, 0.01);
                    Vec3d inner = local(head, yaw, side * 0.18, height * 0.63, 0.075);
                    line(base, tip, ears == 1 ? 0xFFFF9BCB : 0xFFFFB36B);
                    line(tip, inner, ears == 1 ? 0xFFFF9BCB : 0xFFFFB36B);
                    line(inner, base, 0xFFFFD8E8);
                } else if (ears == 3) {
                    Vec3d a = local(head, yaw, side * 0.18, 0.02, 0);
                    Vec3d b = local(head, yaw, side * 0.36, 0.23, 0.02);
                    Vec3d c = local(head, yaw, side * 0.31, 0.42, 0.01);
                    line(a, b, 0xFFE0203A); line(b, c, 0xFFE0203A);
                    line(c, a, 0xFFFF72C6);
                } else if (ears == 4) {
                    Vec3d tip = local(head, yaw, side * 0.32, 0.3, 0);
                    line(base, tip, 0xFF62E8FF);
                    line(tip, local(head, yaw, side * 0.12, 0.13, 0.05), 0xFFB18CFF);
                    line(local(head, yaw, side * 0.12, 0.13, 0.05), base, 0xFF62E8FF);
                }
            }

            int mask = SELECTED[1];
            if (mask > 0) {
                Vec3d left = local(head, yaw, -0.22, -0.31, 0.24);
                Vec3d right = local(head, yaw, 0.22, -0.31, 0.24);
                Vec3d mid = local(head, yaw, 0, -0.43, 0.27);
                int c = mask == 1 ? 0xFF62E8FF : mask == 2 ? 0xFFB18CFF
                        : mask == 3 ? 0xFFFF72C6 : 0xFF7CFFB2;
                line(left, mid, c); line(mid, right, c);
                line(left, right, c);
                if (mask == 2 || mask == 4) {
                    line(left.add(0, 0.08, 0), right.add(0, 0.08, 0), 0xFFFFFFFF);
                    line(left, local(head, yaw, -0.34, -0.2, 0.02), c);
                    line(right, local(head, yaw, 0.34, -0.2, 0.02), c);
                }
            }

            int shoulders = SELECTED[2];
            for (int side = -1; side <= 1; side += 2) {
                Vec3d shoulder = local(chest, yaw, side * 0.34, 0.13, 0.02 + bob);
                if (shoulders == 1) {
                    Vec3d top = shoulder.add(0, 0.16, 0);
                    line(shoulder.add(-0.12, 0, 0), top, accent);
                    line(top, shoulder.add(0.12, 0, 0), accent);
                    line(shoulder.add(-0.12, 0, 0), shoulder.add(0.12, 0, 0), accent);
                } else if (shoulders == 2) {
                    Vec3d orb = shoulder.add(0, 0.12 + bob, 0);
                    ring(orb, 0.11, accent, System.currentTimeMillis() / 500.0);
                    line(shoulder, orb, 0xFFB18CFF);
                } else if (shoulders == 3) {
                    Vec3d drone = shoulder.add(Math.cos(System.currentTimeMillis() / 500.0 + side) * 0.12,
                            0.16 + bob, Math.sin(System.currentTimeMillis() / 500.0 + side) * 0.1);
                    ring(drone, 0.09, 0xFF62E8FF, 0);
                    line(shoulder, drone, 0xFFB18CFF);
                } else if (shoulders == 4) {
                    Vec3d top = shoulder.add(0, 0.18, 0);
                    line(shoulder.add(-0.13, 0, 0), top, 0xFF62E8FF);
                    line(top, shoulder.add(0.13, 0, 0), 0xFFB18CFF);
                    line(shoulder.add(-0.13, 0, 0), shoulder.add(0.13, 0, 0), 0xFFFF72C6);
                }
            }

            int aura = SELECTED[3];
            if (aura > 0) {
                double phase = System.currentTimeMillis() / 900.0;
                if (aura == 1) {
                    ring(head.add(0, 0.38, 0), 0.34, 0xFFFFD76A, phase);
                } else if (aura == 2) {
                    ring(chest.add(0, 0.25, 0), 0.55, 0xFF62E8FF, phase);
                    ring(chest.add(0, 0.25, 0), 0.42, 0xFFFF72C6, -phase);
                } else if (aura == 3) {
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3d heart = local(chest, yaw, side * 0.48, 0.34 + bob, 0.02);
                        line(heart.add(0, 0.06, 0), heart.add(-0.07, 0.12, 0), 0xFFFF72C6);
                        line(heart.add(-0.07, 0.12, 0), heart.add(0, 0.19, 0), 0xFFFF72C6);
                        line(heart.add(0, 0.19, 0), heart.add(0.07, 0.12, 0), 0xFFFF72C6);
                        line(heart.add(0.07, 0.12, 0), heart.add(0, 0.06, 0), 0xFFFF72C6);
                    }
                } else if (aura == 4) {
                    for (int i = 0; i < 4; i++) {
                        double a = phase + i * Math.PI / 2;
                        Vec3d star = head.add(Math.cos(a) * 0.5, 0.12 + Math.sin(a * 2) * 0.08, Math.sin(a) * 0.5);
                        line(star.add(-0.07, 0, 0), star.add(0.07, 0, 0), 0xFFFFFFFF);
                        line(star.add(0, -0.07, 0), star.add(0, 0.07, 0), 0xFF62E8FF);
                    }
                }
            }
        } catch (IllegalStateException ignored) {
            // Рендер-коллектор может быть недоступен в отдельные кадры.
        }
    }

    private static final class StudioScreen extends Screen {
        StudioScreen() { super(Text.literal("Shadowl Visuals — 3D Cosmetics")); }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            context.fill(0, 0, width, height, 0xB9000710);
            int panelW = Math.min(520, width - 24);
            int x = (width - panelW) / 2;
            int y = Math.max(18, height / 2 - 150);
            context.fill(x, y, x + panelW, y + 300, 0xF20B1420);
            context.fill(x, y, x + panelW, y + 3, 0xFF62E8FF);
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("SHADOWL VISUALS  /  COSMETIC STUDIO"),
                    width / 2, y + 14, 0xFFF2F7FC);
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("Выбери украшения — они видны от третьего лица"),
                    width / 2, y + 31, 0xFF9AABBB);

            String[] categories = {"Ушки и рога", "Маски и визоры", "Плечевые аксессуары", "Ауры и эффекты"};
            int rowY = y + 58;
            for (int category = 0; category < ITEMS.length; category++) {
                context.drawTextWithShadow(textRenderer, Text.literal(categories[category]),
                        x + 18, rowY, 0xFF62E8FF);
                int itemY = rowY + 17;
                for (int item = 0; item < ITEMS[category].length; item++) {
                    int col = item % 3;
                    int lineRow = item / 3;
                    int bx = x + 18 + col * ((panelW - 48) / 3);
                    int by = itemY + lineRow * 23;
                    int bw = (panelW - 58) / 3;
                    boolean active = SELECTED[category] == item;
                    context.fill(bx, by, bx + bw, by + 19, active ? 0xFF245064 : 0xFF172635);
                    context.drawCenteredTextWithShadow(textRenderer, Text.literal(ITEMS[category][item]),
                            bx + bw / 2, by + 5, active ? 0xFFFFFFFF : 0xFFB7C6D3);
                }
                rowY += category == 0 ? 70 : 70;
            }
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("K — открыть меню  |  ESC — закрыть"),
                    width / 2, y + 280, 0xFF8295A8);
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
            if (click.button() != 0) return super.mouseClicked(click, doubled);
            int panelW = Math.min(520, width - 24);
            int x = (width - panelW) / 2;
            int y = Math.max(18, height / 2 - 150);
            int rowY = y + 58;
            for (int category = 0; category < ITEMS.length; category++) {
                int itemY = rowY + 17;
                for (int item = 0; item < ITEMS[category].length; item++) {
                    int col = item % 3;
                    int lineRow = item / 3;
                    int bx = x + 18 + col * ((panelW - 48) / 3);
                    int by = itemY + lineRow * 23;
                    int bw = (panelW - 58) / 3;
                    if (click.x() >= bx && click.x() < bx + bw && click.y() >= by && click.y() < by + 19) {
                        SELECTED[category] = item;
                        save();
                        return true;
                    }
                }
                rowY += 70;
            }
            return true;
        }

        @Override public boolean shouldPause() { return false; }
    }
}
