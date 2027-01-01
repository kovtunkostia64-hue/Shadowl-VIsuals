package com.mymod;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Box;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.lwjgl.glfw.GLFW;

public class MyMod implements ClientModInitializer {
    public static KeyBinding zoom;
    public static boolean zoomEnabled = true;
    private static KeyBinding toggle, menu;
    private static boolean showHud = true;
    private static final String[] NAMES = {"FPS", "Координаты", "WASD", "Зум", "CPS", "Пинг", "Часы", "Броня", "Авто-бег",
            "След", "Кит. шляпа", "Круг прыжка", "Эффект удара", "Звук удара", "Прицел", "Цель", "Зелья", "Название", "Яркость",
            "Частицы", "Время", "Без дождя", "Аура", "Крылья", "Блок", "Тонировка", "Небесное сияние", "Trigger Bot", "Aura", "ESP", "Новогодний вайб"};
    private static final boolean[] ON = {true, true, true, true, true, true, true, true, false,
            false, false, true, true, true, false, true, true, true, false,
            false, false, false, false, false, false, false, true, false, false, true, false};
    public static float zoomFactor = 4;
    private static final String[] SET_NAMES = {"Сила зума", "Длина следа", "Толщина следа", "Ширина шляпы",
            "Высота шляпы", "Радиус круга", "Частиц удара", "Тон звука", "Длина прицела", "Отступ прицела", "Оттенок",
            "Вид частиц", "Кол-во частиц", "Время суток", "Радиус ауры", "Шапка", "Крылья", "Рюкзак"};
    private static final int[] SET_MODULE = {3, 9, 9, 10, 10, 11, 12, 13, 14, 14, 17, 19, 19, 20, 22, -1, -1, -1};
    private static final float[][] LIMITS = {{2, 10, 1}, {10, 80, 10}, {1, 8, 1}, {0.3f, 1.2f, 0.1f},
            {0.15f, 0.8f, 0.05f}, {0.4f, 2, 0.2f}, {5, 50, 5}, {0.5f, 2, 0.25f}, {2, 12, 1}, {1, 10, 1}, {0, 3, 1},
            {0, 3, 1}, {1, 20, 1}, {0, 23000, 1000}, {0.5f, 2, 0.25f},
            {0, 7, 1}, {0, 6, 1}, {0, 5, 1}};
    private static final float[] VAL = {4, 30, 3, 0.6f, 0.35f, 0.8f, 15, 1.5f, 5, 3, 0, 0, 5, 18000, 1, 0, 0, 0};
    private static final int[] PALETTE = {0x62E8FF, 0x8B7CFF, 0xFF72C6, 0x7CFFB2};
    private static boolean brightWas;
    private static final int[] BINDS = new int[NAMES.length];
    private static final boolean[] BIND_WAS_DOWN = new boolean[NAMES.length];

    private static Text font(String value) {
        return Text.literal(value).styled(style -> style.withFont(
                new net.minecraft.text.StyleSpriteSource.Font(Identifier.of("minecraft", "uniform"))));
    }

    private static int accent() {
        return PALETTE[(int) VAL[10]];
    }

    private static boolean hasSettings(int module) {
        for (int m : SET_MODULE) if (m == module) return true;
        return false;
    }

    private static java.nio.file.Path settingsFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("mymod-settings.txt");
    }

    private static void saveSettings() {
        ArrayList<String> out = new ArrayList<>();
        for (float v : VAL) out.add(String.valueOf(v));
        for (int key : BINDS) out.add(String.valueOf(key));
        try {
            java.nio.file.Files.write(settingsFile(), out);
        } catch (java.io.IOException ignored) {
        }
        zoomFactor = VAL[0];
    }

    private static void loadSettings() {
        try {
            var in = java.nio.file.Files.readAllLines(settingsFile());
            for (int i = 0; i < in.size() && i < VAL.length; i++) {
                VAL[i] = Math.max(LIMITS[i][0], Math.min(LIMITS[i][1], Float.parseFloat(in.get(i))));
            }
            for (int i = 0; i < BINDS.length && VAL.length + i < in.size(); i++) {
                BINDS[i] = Math.max(0, Integer.parseInt(in.get(VAL.length + i)));
            }
        } catch (java.io.IOException | RuntimeException ignored) {
        }
        zoomFactor = VAL[0];
        ON[10] = VAL[15] > 0;
        ON[23] = VAL[16] > 0;
    }

    private static final ArrayDeque<Long> left = new ArrayDeque<>(), right = new ArrayDeque<>();
    private static final ArrayList<Vec3d> trail = new ArrayList<>();
    private static boolean leftWas, rightWas, wasOnGround;

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("mymod", "main"));
        zoom = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mymod.zoom", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, category));
        toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mymod.hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, category));
        menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Mod menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        load();
        loadSettings();
        ClientTickEvents.END_CLIENT_TICK.register(MyMod::tick);
        HudElementRegistry.addLast(Identifier.of("mymod", "hud"), (context, tickCounter) -> render(context));
        // hide the vanilla crosshair while ours is on
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (context, tickCounter) -> {
            if (!(showHud && ON[14])) vanilla.render(context, tickCounter);
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> drawWorld());

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient()) {
                if (ON[12]) {
                    for (int i = 0; i < (int) VAL[6]; i++) {
                        MinecraftClient.getInstance().world.addParticleClient(ParticleTypes.CRIT,
                                entity.getX() + Math.random() - 0.5, entity.getY() + Math.random() * 1.8,
                                entity.getZ() + Math.random() - 0.5, 0, 0, 0);
                    }
                }
                if (ON[13]) player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, VAL[7]);
            }
            return ActionResult.PASS;
        });
    }

    private static void tick(MinecraftClient client) {
        while (toggle.wasPressed()) showHud = !showHud;
        while (menu.wasPressed()) client.setScreen(new Menu());
        if (client.player == null || client.world == null) {
            trail.clear();
            return;
        }
        if (ON[8] && client.currentScreen == null) client.options.sprintKey.setPressed(true);
        for (int i = 0; i < BINDS.length; i++) {
            boolean down = BINDS[i] >= 1000
                    ? org.lwjgl.glfw.GLFW.glfwGetMouseButton(client.getWindow().getHandle(), BINDS[i] - 1000) == GLFW.GLFW_PRESS
                    : BINDS[i] > 0 && InputUtil.isKeyPressed(client.getWindow(), BINDS[i]);
            if (down && !BIND_WAS_DOWN[i] && client.currentScreen == null) {
                ON[i] = !ON[i];
                if (i == 3) zoomEnabled = ON[i];
            }
            BIND_WAS_DOWN[i] = down;
        }

        if (ON[28] && client.currentScreen == null && client.interactionManager != null
                && client.player.getAttackCooldownProgress(0.5f) >= 1.0f) {
            net.minecraft.entity.player.PlayerEntity target = nearestPlayer(client, 3.0);
            if (target != null) {
                client.interactionManager.attackEntity(client.player, target);
                client.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            }
        }

        // Trigger Bot: attack only a player currently under the crosshair.
        if (ON[27] && client.currentScreen == null && client.interactionManager != null
                && client.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult target
                && target.getEntity() instanceof net.minecraft.entity.player.PlayerEntity
                && target.getEntity() != client.player && target.getEntity().isAlive()
                && client.player.getAttackCooldownProgress(0.5f) >= 1.0f) {
            client.interactionManager.attackEntity(client.player, target.getEntity());
            client.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        }

        double x = client.player.getX(), y = client.player.getY(), z = client.player.getZ();
        if (ON[9]) trail.add(new Vec3d(x, y + 0.1, z));
        else trail.clear();
        if (trail.size() > (int) VAL[1]) trail.remove(0);

        if (ON[11] && wasOnGround && !client.player.isOnGround() && client.player.getVelocity().y > 0) {
            DustParticleEffect dust = new DustParticleEffect(accent(), 0.6f);
            for (int i = 0; i < 30; i++) {
                double a = Math.PI * 2 * i / 30;
                client.world.addParticleClient(dust, x + Math.cos(a) * VAL[5], y + 0.05, z + Math.sin(a) * VAL[5], 0, 0, 0);
            }
        }
        wasOnGround = client.player.isOnGround();

        var vision = net.minecraft.entity.effect.StatusEffects.NIGHT_VISION;
        if (ON[18]) client.player.addStatusEffect(new StatusEffectInstance(vision, 400, 0, false, false, false));
        else if (brightWas) client.player.removeStatusEffect(vision);
        brightWas = ON[18];

        if (ON[19]) {
            var types = new net.minecraft.particle.SimpleParticleType[] {
                    ParticleTypes.END_ROD, ParticleTypes.SNOWFLAKE, ParticleTypes.CHERRY_LEAVES, ParticleTypes.FIREFLY};
            for (int i = 0; i < (int) VAL[12]; i++) {
                client.world.addParticleClient(types[(int) VAL[11]], x + Math.random() * 24 - 12,
                        y + Math.random() * 7, z + Math.random() * 24 - 12, 0, 0, 0);
            }
        }
        if (ON[20]) client.world.setTime(client.world.getTime(), (long) VAL[13], false);
        if (ON[26] && client.world.getTime() % 2 == 0) {
            double a = Math.random() * Math.PI * 2;
            double radius = 7 + Math.random() * 9;
            int[] skyColors = {0xFF62E8FF, 0xFF8B7CFF, 0xFFFF72C6, 0xFF7CFFB2};
            DustParticleEffect glow = new DustParticleEffect(skyColors[(int)(Math.random() * skyColors.length)], 1.15f);
            client.world.addParticleClient(glow, x + Math.cos(a) * radius, y + 10 + Math.random() * 7,
                    z + Math.sin(a) * radius, 0, 0.006, 0);
        }
        if (ON[21]) client.world.setRainGradient(0);

        // New Year ambience: steady visible snowfall with throttled particle work.
        if (ON[30]) {
            long worldTime = client.world.getTime();
            if ((worldTime & 1L) == 0L) {
                java.util.concurrent.ThreadLocalRandom random =
                        java.util.concurrent.ThreadLocalRandom.current();
                for (int i = 0; i < 4; i++) {
                    double sx = x + random.nextDouble(-12.0, 12.0);
                    double sy = y + random.nextDouble(9.0, 16.0);
                    double sz = z + random.nextDouble(-12.0, 12.0);
                    client.world.addParticleClient(ParticleTypes.SNOWFLAKE, sx, sy, sz,
                            random.nextDouble(-0.008, 0.008),
                            random.nextDouble(-0.085, -0.055),
                            random.nextDouble(-0.008, 0.008));
                }
            }
            // One decorative sparkle every 12 ticks instead of spawning it continuously.
            if (worldTime % 12L == 0L) {
                int colorIndex = (int) ((worldTime / 12L) & 3L);
                int color = switch (colorIndex) {
                    case 0 -> 0xFFFFD166;
                    case 1 -> 0xFFFF6B6B;
                    case 2 -> 0xFF7CFFB2;
                    default -> 0xFF8BD5FF;
                };
                DustParticleEffect sparkle = new DustParticleEffect(color, 0.8f);
                client.world.addParticleClient(sparkle, x + 2.0, y + 2.5, z + 2.0, 0, 0.015, 0);
            }
        }
    }

    private static net.minecraft.entity.player.PlayerEntity nearestPlayer(MinecraftClient client, double range) {
        if (client.player == null || client.world == null) return null;
        net.minecraft.entity.player.PlayerEntity best = null;
        double bestDistance = range * range;
        for (var candidate : client.world.getPlayers()) {
            if (candidate == client.player || !candidate.isAlive() || candidate.isSpectator()) continue;
            double distance = client.player.squaredDistanceTo(candidate);
            if (distance < bestDistance && client.player.canSee(candidate)) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    private static void drawWorld() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        try {
            for (int i = 1; i < trail.size(); i++) {
                int color = (255 * i / trail.size()) << 24 | accent();
                for (double up = 0; up < 0.6; up += 0.15) {
                    GizmoDrawing.line(trail.get(i - 1).add(0, up, 0), trail.get(i).add(0, up, 0), color, VAL[2]);
                }
            }
            float tick = client.getRenderTickCounter().getTickProgress(false);
            Vec3d feet = client.player.getLerpedPos(tick);
            boolean third = !client.options.getPerspective().isFirstPerson();
            if (ON[26]) {
                double phase = System.currentTimeMillis() / 1800.0;
                for (int band = 0; band < 3; band++) {
                    double radius = 8.0 + band * 2.2;
                    int skyColor = new int[] {0xAA62E8FF, 0x998B7CFF, 0x88FF72C6}[band];
                    for (int i = 0; i < 48; i++) {
                        double a = phase + Math.PI * 2 * i / 48.0;
                        double b = phase + Math.PI * 2 * (i + 1) / 48.0;
                        Vec3d p1 = feet.add(Math.cos(a) * radius, 10.5 + band * 1.1 + Math.sin(a * 2 + phase) * 0.7, Math.sin(a) * radius);
                        Vec3d p2 = feet.add(Math.cos(b) * radius, 10.5 + band * 1.1 + Math.sin(b * 2 + phase) * 0.7, Math.sin(b) * radius);
                        GizmoDrawing.line(p1, p2, skyColor, 2.0f);
                    }
                }
            }
            if (ON[22]) {
                double turn = System.currentTimeMillis() % 3000 / 3000.0 * Math.PI * 2;
                for (int i = 0; i < 36; i++) {
                    if (i % 12 > 7) continue;
                    double a = turn + Math.PI * 2 * i / 36, b = turn + Math.PI * 2 * (i + 1) / 36;
                    GizmoDrawing.line(feet.add(Math.cos(a) * VAL[14], 0.1, Math.sin(a) * VAL[14]),
                            feet.add(Math.cos(b) * VAL[14], 0.1, Math.sin(b) * VAL[14]), 0xFF000000 | accent(), 4.0f);
                }
            }
            if (third) cosmetics(client, feet);

            if (ON[24] && client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit
                    && hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
                var pos = hit.getBlockPos();
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit <= 4; bit *= 2) {
                        if ((i & bit) != 0) continue;
                        int j = i | bit;
                        GizmoDrawing.line(new Vec3d(pos.getX() + (i & 1), pos.getY() + (i >> 1 & 1), pos.getZ() + (i >> 2)),
                                new Vec3d(pos.getX() + (j & 1), pos.getY() + (j >> 1 & 1), pos.getZ() + (j >> 2)),
                                0xFF000000 | accent(), 3.0f);
                    }
                }
            }
        } catch (IllegalStateException ignored) {
            // no gizmo collector at this point: skip drawing instead of crashing
        }
    }

    private static final String[][] COSMETICS = {
            {"Нет", "Китайская", "Нимб", "Корона", "Рога", "Цилиндр", "Кристалл", "Галактика"},
            {"Нет", "Энергия", "Ангел", "Демон", "Бабочка", "Пиксель", "Лёд"},
            {"Нет", "Рюкзак", "Джетпак", "Катаны", "Голограмма", "Дрон"}};

    private static void draw(Vec3d a, Vec3d b, int color) {
        GizmoDrawing.line(a, b, color, 3.5f);
    }

    private static void circle(Vec3d center, double r, int color) {
        for (int i = 0; i < 32; i++) {
            double a = Math.PI * 2 * i / 32, b = Math.PI * 2 * (i + 1) / 32;
            draw(center.add(Math.cos(a) * r, 0, Math.sin(a) * r), center.add(Math.cos(b) * r, 0, Math.sin(b) * r), color);
        }
    }

    // point relative to the body: x to the side, y up, z behind the back
    private static Vec3d at(Vec3d feet, double yaw, double x, double y, double z) {
        return feet.add(Math.cos(yaw) * x + Math.sin(yaw) * z, y, Math.sin(yaw) * x - Math.cos(yaw) * z);
    }

    private static void shape(Vec3d feet, double yaw, double dir, double spread, double base, int color, double[][] points) {
        Vec3d root = at(feet, yaw, 0, base, 0.22), previous = root;
        for (double[] q : points) {
            Vec3d next = at(feet, yaw, dir * q[0], base + q[1], 0.22 + q[0] * spread);
            draw(previous, next, color);
            draw(root, next, color & 0x80FFFFFF);
            previous = next;
        }
        draw(previous, root, color);
    }

    // Add a genuinely filled 3D cuboid to the world gizmo renderer.
    // The eight corners are rotated around the player's body yaw before the bounds are built.
    private static void solidBox(Vec3d feet, double yaw, double x, double y, double z,
                                 double sx, double sy, double sz, int color) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (int ix = -1; ix <= 1; ix += 2) {
            for (int iy = -1; iy <= 1; iy += 2) {
                for (int iz = -1; iz <= 1; iz += 2) {
                    Vec3d p = at(feet, yaw, x + ix * sx * 0.5, y + iy * sy * 0.5, z + iz * sz * 0.5);
                    minX = Math.min(minX, p.x); minY = Math.min(minY, p.y); minZ = Math.min(minZ, p.z);
                    maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y); maxZ = Math.max(maxZ, p.z);
                }
            }
        }
        GizmoDrawing.box(new Box(minX, minY, minZ, maxX, maxY, maxZ), DrawStyle.filled(color));
    }

    private static void cosmetics(MinecraftClient client, Vec3d feet) {
        double yaw = Math.toRadians(client.player.bodyYaw);
        double sneak = client.player.isSneaking() ? 0.25 : 0.0;
        double headY = client.player.getHeight() + 0.08;
        int hat = ON[10] ? (int) VAL[15] : 0;
        int wings = ON[23] ? (int) VAL[16] : 0;
        int pack = (int) VAL[17];
        int accentColor = 0xFF000000 | accent();

        // Detailed voxel-style cosmetics: layered shells, trim, gems and animated accents.
        double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 360.0);
        double bob = Math.sin(System.currentTimeMillis() / 520.0) * 0.025;
        if (hat == 1) { // classic cap
            solidBox(feet, yaw, 0, headY + 0.02 + bob, 0, 0.72, 0.12, 0.72, 0xFF172536);
            solidBox(feet, yaw, 0, headY + 0.15 + bob, 0.02, 0.48, 0.20, 0.48, 0xFF263B59);
            solidBox(feet, yaw, 0, headY + 0.04 + bob, -0.43, 0.62, 0.06, 0.28, 0xFF55DDF2);
            solidBox(feet, yaw, 0, headY + 0.255 + bob, 0.02, 0.10, 0.035, 0.10, 0xFFFFD66B);
        } else if (hat == 2) { // halo
            for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24.0;
                double shimmer = 0.025 * Math.sin(a * 3 + pulse * 2);
                solidBox(feet, yaw, Math.cos(a) * 0.31, headY + 0.30 + shimmer + bob,
                        Math.sin(a) * 0.31, 0.105, 0.045, 0.105,
                        i % 3 == 0 ? 0xFFFFF2B0 : 0xFFFFD85C);
            }
        } else if (hat == 3) { // crown
            solidBox(feet, yaw, 0, headY + 0.04 + bob, 0, 0.62, 0.12, 0.58, 0xFFB77A19);
            solidBox(feet, yaw, 0, headY + 0.105 + bob, 0, 0.56, 0.035, 0.52, 0xFFFFD34D);
            for (int i = 0; i < 5; i++) {
                double x = -0.25 + i * 0.125;
                solidBox(feet, yaw, x, headY + 0.17 + (i % 2) * 0.09, 0, 0.10, 0.22, 0.12, 0xFFFFE68A);
            }
            solidBox(feet, yaw, 0, headY + 0.04, -0.30, 0.18, 0.08, 0.035, 0xFF62E8FF);
        } else if (hat == 4) { // horns
            for (int side = -1; side <= 1; side += 2) {
                solidBox(feet, yaw, side * 0.23, headY + 0.16, 0, 0.16, 0.28, 0.16, 0xFFE0203A);
                solidBox(feet, yaw, side * 0.31, headY + 0.31, 0, 0.10, 0.20, 0.10, 0xFFFF6474);
            }
        } else if (hat == 5) { // top hat
            solidBox(feet, yaw, 0, headY + 0.03, 0, 0.76, 0.09, 0.70, 0xFF171923);
            solidBox(feet, yaw, 0, headY + 0.27, 0, 0.48, 0.42, 0.46, 0xFF242638);
            solidBox(feet, yaw, 0, headY + 0.08, -0.235, 0.49, 0.06, 0.025, 0xFF62E8FF);
        } else if (hat == 6) { // crystal
            solidBox(feet, yaw, 0, headY + 0.20 + bob, 0, 0.24, 0.40, 0.24, 0xFF168BAA);
            solidBox(feet, yaw, 0, headY + 0.43 + bob, 0, 0.12, 0.16, 0.12, 0xFFB18CFF);
            solidBox(feet, yaw, 0, headY + 0.12 + bob, -0.14, 0.08, 0.22, 0.06, 0xFFDAFFFF);
            solidBox(feet, yaw, 0.13, headY + 0.22 + bob, -0.02, 0.035, 0.25, 0.035, 0xFFB9F7FF);
        } else if (hat == 7) { // galaxy crown
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10.0;
                solidBox(feet, yaw, Math.cos(a) * 0.27, headY + 0.17 + (i % 2) * 0.09,
                        Math.sin(a) * 0.27, 0.14, 0.18, 0.14,
                        i % 2 == 0 ? 0xFF62E8FF : 0xFFFF72C6);
            }
        }

        // Wings are built from overlapping solid feather segments with a slight flap.
        double flap = Math.sin(System.currentTimeMillis() / 260.0) * 0.16;
        if (wings > 0) {
            for (int side = -1; side <= 1; side += 2) {
                int wingColor = switch (wings) {
                    case 1 -> accentColor;
                    case 2 -> 0xFFF4F7FF;
                    case 3 -> 0xFFE04455;
                    case 4 -> 0xFFFF82D1;
                    case 5 -> 0xFF62E8FF;
                    default -> 0xFFBCEBFF;
                };
                for (int feather = 0; feather < 7; feather++) {
                    double outward = 0.32 + feather * 0.135;
                    double down = feather * 0.105;
                    double lift = flap * (0.35 + feather * 0.14);
                    solidBox(feet, yaw, side * outward, 1.22 - sneak + lift - down * 0.22,
                            0.24 + feather * 0.035, 0.19, 0.43 - feather * 0.025,
                            0.13, wingColor);
                    solidBox(feet, yaw, side * (outward + 0.015), 1.22 - sneak + lift - down,
                            0.30 + feather * 0.035, 0.105, 0.24, 0.075,
                            wings == 3 ? 0xFFFF8792 : (wings == 2 ? 0xFFFFFFFF : 0xFFBCEBFF));
                    if (wings == 2 || wings == 6) {
                        solidBox(feet, yaw, side * (outward + 0.02), 1.16 - sneak - down,
                                0.34 + feather * 0.035, 0.12, 0.30, 0.10, 0xFFDAEFFF);
                    } else if (wings == 3) {
                        solidBox(feet, yaw, side * (outward + 0.04), 1.12 - sneak - down,
                                0.32, 0.13, 0.22, 0.12, 0xFF8C1830);
                    }
                }
                solidBox(feet, yaw, side * 0.30, 1.20 - sneak, 0.20, 0.22, 0.30, 0.20,
                        wings == 2 ? 0xFFFFE8A8 : wingColor);
            }
        }

        // Back accessories: fully filled backpack / jetpack / blades / hologram / drone.
        double backY = 0.88 - sneak;
        if (pack == 1) {
            solidBox(feet, yaw, 0, backY, 0.30, 0.52, 0.62, 0.30, 0xFF26364A);
            solidBox(feet, yaw, 0, backY + 0.08, 0.47, 0.38, 0.34, 0.055, accentColor);
            solidBox(feet, yaw, 0, backY + 0.08, 0.505, 0.20, 0.16, 0.025, 0xFFBCEBFF);
            solidBox(feet, yaw, 0, backY + 0.36, 0.32, 0.58, 0.07, 0.34, 0xFF52657A);
            solidBox(feet, yaw, 0, backY - 0.20, 0.47, 0.22, 0.08, 0.055, 0xFFE8F4FF);
            for (int side = -1; side <= 1; side += 2)
                solidBox(feet, yaw, side * 0.30, backY, 0.20, 0.09, 0.48, 0.10, 0xFF52657A);
        } else if (pack == 2) {
            for (int side = -1; side <= 1; side += 2) {
                solidBox(feet, yaw, side * 0.31, backY, 0.30, 0.18, 0.58, 0.22, 0xFF9BAFC4);
                solidBox(feet, yaw, side * 0.31, backY - 0.34, 0.30, 0.22, 0.12, 0.24, 0xFFFF8A1F);
                solidBox(feet, yaw, side * 0.31, backY + 0.32, 0.30, 0.22, 0.12, 0.24, 0xFF62E8FF);
            }
            solidBox(feet, yaw, 0, backY, 0.25, 0.36, 0.48, 0.22, 0xFF303C50);
        } else if (pack == 3) {
            for (int side = -1; side <= 1; side += 2) {
                solidBox(feet, yaw, side * 0.28, backY + 0.10, 0.30, 0.12, 0.90, 0.12, 0xFFDDE6F0);
                solidBox(feet, yaw, side * 0.38, backY + 0.53, 0.30, 0.16, 0.18, 0.16, accentColor);
            }
        } else if (pack == 4) {
            solidBox(feet, yaw, 0, backY + 0.12, 0.30, 0.48, 0.70, 0.06, 0x5535DDF2);
            solidBox(feet, yaw, 0, backY + 0.12, 0.35, 0.34, 0.54, 0.05, 0x886B69FF);
        } else if (pack == 5) {
            double phase = System.currentTimeMillis() / 500.0;
            double hover = Math.sin(phase * 1.4) * 0.08;
            for (int side = -1; side <= 1; side += 2) {
                double dx = Math.cos(phase + side) * 0.42;
                double dz = Math.sin(phase + side) * 0.24;
                solidBox(feet, yaw, side * 0.28 + dx, backY + 0.28 + hover,
                        0.28 + dz, 0.26, 0.16, 0.24, 0xFF62E8FF);
                solidBox(feet, yaw, side * 0.28 + dx, backY + 0.28 + hover,
                        0.28 + dz, 0.12, 0.24, 0.12, 0xFFB18CFF);
            }
        }
    }

    private static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!showHud || client.player == null || client.options.hudHidden
                || client.currentScreen instanceof Editor) return;
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();

        // Keep the user's saved HUD coordinates; only the visual theme is customized.

        boolean l = client.options.attackKey.isPressed(), r = client.options.useKey.isPressed();
        long now = System.currentTimeMillis();
        if (l && !leftWas) left.add(now);
        if (r && !rightWas) right.add(now);
        leftWas = l;
        rightWas = r;
        while (!left.isEmpty() && now - left.peek() > 1000) left.poll();
        while (!right.isEmpty() && now - right.peek() > 1000) right.poll();

        if (ON[25]) context.fill(0, 0, w, h, 0x18000000 | accent());
        for (Elem e : ELEMS) if (e.visible()) e.draw(context);
        if (ON[14]) {
            int cx = w / 2, cy = h / 2, len = (int) VAL[8], gap = (int) VAL[9];
            int c = 0xFF000000 | accent();
            context.fill(cx - gap - len, cy, cx - gap, cy + 1, c);
            context.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, c);
            context.fill(cx, cy - gap - len, cx + 1, cy - gap, c);
            context.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, c);
        }
        // 2D player list: stays visible even when players are behind blocks.
        if (ON[29] && client.world != null) {
            var nearby = client.world.getPlayers().stream()
                    .filter(p -> p != client.player && p.isAlive() && !p.isSpectator()
                            && client.player.squaredDistanceTo(p) <= 100.0 * 100.0)
                    .sorted(java.util.Comparator.comparingDouble(p -> client.player.squaredDistanceTo(p)))
                    .limit(8).toList();
            int panelX = w - 164, panelY = 12;
            context.fill(panelX, panelY, w - 10, panelY + 25 + nearby.size() * 17, 0xC9101722);
            context.fill(panelX, panelY, w - 10, panelY + 2, 0xFF000000 | accent());
            context.drawTextWithShadow(client.textRenderer, font("ESP  /  PLAYERS"),
                    panelX + 8, panelY + 8, 0xFF62E8FF);
            for (int i = 0; i < nearby.size(); i++) {
                var p = nearby.get(i);
                int distance = (int) Math.round(client.player.distanceTo(p));
                context.drawTextWithShadow(client.textRenderer,
                        font(p.getName().getString() + "  " + distance + "m"),
                        panelX + 8, panelY + 27 + i * 17, 0xFFE7EDF5);
            }
        }
    }

    private static final Elem[] ELEMS = {
            new Elem("Название", 17, 5, 5), new Elem("FPS", 0, 5, 25), new Elem("CPS", 4, 5, 45), new Elem("Пинг", 5, 5, 65),
            new Elem("Часы", 6, 5, 85), new Elem("Координаты", 1, 5, 105), new Elem("Зелья", 16, 5, 125),
            new Elem("WASD", 2, 5, 150), new Elem("Скорость", -1, 110, 5), new Elem("Биом", -1, 110, 25),
            new Elem("День мира", -1, 110, 45), new Elem("Свет", -1, 110, 65), new Elem("Память", -1, 110, 85),
            new Elem("Время в игре", -1, 110, 105),
            new Elem("Броня", 7, 220, 5), new Elem("Цель", 15, 220, 90),
            new Elem("Клавиши", -1, 220, 130)};
    private static final long START = System.currentTimeMillis();

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("mymod-hud.txt");
    }

    private static void save() {
        ArrayList<String> out = new ArrayList<>();
        for (Elem e : ELEMS) out.add(e.x + " " + e.y + " " + e.scale + " " + e.visible());
        try {
            java.nio.file.Files.write(file(), out);
        } catch (java.io.IOException ignored) {
        }
    }

    private static void load() {
        try {
            var in = java.nio.file.Files.readAllLines(file());
            for (int i = 0; i < in.size() && i < ELEMS.length; i++) ELEMS[i].set(in.get(i));
        } catch (java.io.IOException | RuntimeException ignored) {
        }
    }

    private static class Elem {
        final String name;
        final int id, startX, startY;
        int x, y, w = 60, h = 16;
        float scale = 1;
        int color;
        boolean extra;

        Elem(String name, int id, int x, int y) {
            this.name = name;
            this.id = id;
            this.x = startX = x;
            this.y = startY = y;
        }

        boolean visible() {
            return id < 0 ? extra : ON[id];
        }

        void show(boolean value) {
            if (id < 0) extra = value;
            else ON[id] = value;
        }

        String state() {
            return x + " " + y + " " + scale + " " + visible() + " " + color;
        }

        void set(String line) {
            String[] a = line.split(" ");
            x = Integer.parseInt(a[0]);
            y = Integer.parseInt(a[1]);
            scale = Float.parseFloat(a[2]);
            show(Boolean.parseBoolean(a[3]));
            color = a.length > 4 ? Integer.parseInt(a[4]) : 0;
        }

        boolean over(double mx, double my) {
            return mx >= x && mx < x + w * scale && my >= y && my < y + h * scale;
        }

        private ArrayList<String> text(MinecraftClient c) {
            ArrayList<String> t = new ArrayList<>();
            var p = c.player;
            switch (name) {
                case "Название" -> t.add("Shadowl Visuals  |  "
                        + (c.getCurrentServerEntry() == null ? "одиночная игра" : c.getCurrentServerEntry().address)
                        + "  |  " + c.getCurrentFps() + " fps  |  " + c.getSession().getUsername());
                case "Клавиши" -> {
                    t.add("Зум   [" + zoom.getBoundKeyLocalizedText().getString() + "]");
                    t.add("Меню   [" + menu.getBoundKeyLocalizedText().getString() + "]");
                    t.add("HUD   [" + toggle.getBoundKeyLocalizedText().getString() + "]");
                }
                case "FPS" -> t.add(c.getCurrentFps() + " FPS");
                case "CPS" -> t.add(left.size() + " | " + right.size() + " CPS");
                case "Пинг" -> {
                    PlayerListEntry entry = c.getNetworkHandler() == null ? null
                            : c.getNetworkHandler().getPlayerListEntry(p.getUuid());
                    t.add((entry == null ? 0 : entry.getLatency()) + " мс");
                }
                case "Часы" -> t.add(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
                case "Координаты" -> t.add(String.format("X %.0f  Y %.0f  Z %.0f", p.getX(), p.getY(), p.getZ()));
                case "Зелья" -> {
                    for (StatusEffectInstance e : p.getStatusEffects()) {
                        t.add(e.getEffectType().value().getName().getString() + " " + (e.getAmplifier() + 1) + ": "
                                + (e.isInfinite() ? "∞" : e.getDuration() / 20 + " с"));
                    }
                    if (t.isEmpty()) t.add("Нет эффектов");
                }
                case "Скорость" -> t.add(String.format("%.1f бл/с",
                        Math.hypot(p.getX() - p.lastX, p.getZ() - p.lastZ) * 20));
                case "Биом" -> t.add(c.world.getBiome(p.getBlockPos()).getKey()
                        .map(k -> Text.translatable("biome.minecraft." + k.getValue().getPath()).getString()).orElse("?"));
                case "День мира" -> t.add("День " + c.world.getTimeOfDay() / 24000);
                case "Свет" -> t.add("Свет: " + c.world.getLightLevel(p.getBlockPos()));
                case "Память" -> t.add("Память: "
                        + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576 + " МБ");
                case "Время в игре" -> {
                    long sec = (System.currentTimeMillis() - START) / 1000;
                    t.add(String.format("%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60));
                }
            }
            return t;
        }

        void draw(DrawContext context) {
            MinecraftClient c = MinecraftClient.getInstance();
            var m = context.getMatrices();
            m.pushMatrix();
            m.translate(x, y);
            m.scale(scale, scale);
            if (name.equals("WASD")) {
                w = 64;
                h = 42;
                key(context, "W", c.options.forwardKey, 22, 0);
                key(context, "A", c.options.leftKey, 0, 22);
                key(context, "S", c.options.backKey, 22, 22);
                key(context, "D", c.options.rightKey, 44, 22);
            } else if (name.equals("Броня")) {
                w = 18;
                h = 72;
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                for (int i = 0; i < slots.length; i++) {
                    ItemStack stack = c.player.getEquippedStack(slots[i]);
                    context.drawItem(stack, 1, 1 + i * 18);
                    context.drawStackOverlay(c.textRenderer, stack, 1, 1 + i * 18);
                }
            } else if (name.equals("Цель")) {
                w = 130;
                h = 34;
                LivingEntity target = c.targetedEntity instanceof LivingEntity found ? found : null;
                if (target != null || c.currentScreen instanceof Editor) {
                    LivingEntity shown = target == null ? c.player : target;
                    float part = Math.max(0, Math.min(1, shown.getHealth() / shown.getMaxHealth()));
                    context.fill(0, 0, w, h, 0xD9101722);
                    context.fill(0, 0, w, 1, 0xFF394657);
                    context.fill(0, 1, 2, h - 1, 0xFF55D6BE);
                    if (shown instanceof net.minecraft.client.network.AbstractClientPlayerEntity player) {
                        net.minecraft.client.gui.PlayerSkinDrawer.draw(context, player.getSkin(), 5, 5, 24);
                    } else {
                        context.fill(5, 5, 29, 29, 0xFF245D5A);
                    }
                    context.drawTextWithShadow(c.textRenderer, font(shown.getName().getString()), 34, 4, 0xFFFFFFFF);
                    context.drawTextWithShadow(c.textRenderer,
                            font(String.format("дистанция: %.1f бл.", c.player.distanceTo(shown))), 34, 15, 0xFF91A4B7);
                    context.fill(34, 27, 125, 30, 0xFF2A1A42);
                    context.fill(34, 27, 34 + (int) (91 * part), 30, 0xFF000000 | accent());
                }
            } else {
                ArrayList<String> t = text(c);
                boolean panel = name.equals("Клавиши") || name.equals("Зелья")
                        || name.equals("Название") || name.equals("Часы");
                if (panel) t.add(0, name.equals("Зелья") ? "EFFECTS"
                        : name.equals("Название") ? "SESSION"
                        : name.equals("Часы") ? "LOCAL TIME" : name);
                w = panel ? 90 : 50;
                for (String line : t) w = Math.max(w, c.textRenderer.getWidth(font(line)) + 12);
                h = t.size() * 11 + 5;
                // Compact glass-style HUD card with a restrained cyan accent.
                context.fill(0, 0, w, h, 0xD9101722);
                context.fill(0, 0, w, 1, 0xFF394657);
                context.fill(0, 1, 2, h - 1, 0xFF55D6BE);
                context.fill(4, h - 2, w - 4, h - 1, 0x553F6570);
                if (panel) {
                    context.fill(6, 14, w - 6, 15, 0x6655D6BE);
                    context.fill(w - 5, 4, w - 3, h - 4, 0x4455D6BE);
                }
                for (int i = 0; i < t.size(); i++) {
                    context.drawCenteredTextWithShadow(c.textRenderer, font(t.get(i)), w / 2, 4 + i * 11,
                            color == 0 ? (i == 0 && panel ? 0xFF55D6BE : 0xFFEAF1F7)
                                    : 0xFF000000 | PALETTE[color - 1]);
                }
            }
            m.popMatrix();
        }
    }

    private static void key(DrawContext context, String name, KeyBinding key, int x, int y) {
        context.fill(x, y, x + 20, y + 20, key.isPressed() ? 0xD0A855F7 : 0xB01A0E2E);
        context.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, font(name), x + 10, y + 6, 0xFFFFFFFF);
    }

    private static class Editor extends Screen {
        private static final String[] BUTTONS = {"+ Добавить", "Сетка", "Отменить", "Сбросить", "Готово"};
        private final ArrayDeque<String[]> history = new ArrayDeque<>();
        private Elem selected;
        private boolean adding, grid, dragging;
        private double dx, dy;

        Editor() {
            super(Text.literal("Редактор HUD"));
        }

        private void remember() {
            String[] state = new String[ELEMS.length];
            for (int i = 0; i < ELEMS.length; i++) state[i] = ELEMS[i].state();
            history.push(state);
        }

        private int bx(int i) {
            return width / 2 - 180 + i * 72;
        }

        private int ax(int i) {
            return width / 2 - 174 + (i % 3) * 118;
        }

        private int ay(int i) {
            return height / 2 - 66 + (i / 3) * 24;
        }

        private static boolean in(double mx, double my, int x, int y, int w, int h) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        private void box(DrawContext context, String label, int x, int y, int w, boolean hot) {
            context.fill(x, y, x + w, y + 20, hot ? 0xFF5B2A8C : 0xF0241438);
            context.drawCenteredTextWithShadow(textRenderer, font(label), x + w / 2, y + 6, 0xFFFFFFFF);
        }

        @Override
        public void render(DrawContext context, int mx, int my, float delta) {
            if (grid) {
                for (int x = 0; x < width; x += 20) context.fill(x, 0, x + 1, height, 0x30FFFFFF);
                for (int y = 0; y < height; y += 20) context.fill(0, y, width, y + 1, 0x30FFFFFF);
            }
            for (Elem e : ELEMS) {
                if (!e.visible()) continue;
                e.draw(context);
                if (e == selected) {
                    context.fill(e.x, e.y + (int) (e.h * e.scale), e.x + (int) (e.w * e.scale),
                            e.y + (int) (e.h * e.scale) + 2, (0xFF000000 | accent()));
                }
            }
            if (adding) {
                context.fill(width / 2 - 182, height / 2 - 90, width / 2 + 182, height / 2 + 56, 0xF0160C28);
                context.drawCenteredTextWithShadow(textRenderer, font("Добавить элемент"), width / 2, height / 2 - 82, 0xFFFFFFFF);
                for (int i = 0; i < ELEMS.length; i++) {
                    box(context, ELEMS[i].name + (ELEMS[i].visible() ? " ✔" : " +"), ax(i), ay(i), 112,
                            in(mx, my, ax(i), ay(i), 112, 20));
                }
            }
            for (int i = 0; i < BUTTONS.length; i++) {
                box(context, BUTTONS[i], bx(i), height - 62, 70, in(mx, my, bx(i), height - 62, 70, 20));
            }
            context.drawCenteredTextWithShadow(textRenderer, font("ЛКМ: двигать  ПКМ: цвет  Колесо: размер  Del: убрать"), width / 2, height - 36, 0xFFCCCCCC);
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
            double mx = click.x(), my = click.y();
            if (click.button() == 1) {
                for (Elem e : ELEMS) {
                    if (e.visible() && e.over(mx, my)) {
                        remember();
                        e.color = (e.color + 1) % 5;
                    }
                }
                return true;
            }
            if (click.button() != 0) return false;
            for (int i = 0; i < BUTTONS.length; i++) {
                if (!in(mx, my, bx(i), height - 62, 70, 20)) continue;
                if (i == 0) adding = !adding;
                if (i == 1) grid = !grid;
                if (i == 2 && !history.isEmpty()) {
                    String[] state = history.pop();
                    for (int n = 0; n < ELEMS.length; n++) ELEMS[n].set(state[n]);
                }
                if (i == 3) {
                    remember();
                    for (Elem e : ELEMS) {
                        e.x = e.startX;
                        e.y = e.startY;
                        e.scale = 1;
                    }
                }
                if (i == 4) close();
                return true;
            }
            if (adding) {
                for (int i = 0; i < ELEMS.length; i++) {
                    if (in(mx, my, ax(i), ay(i), 112, 20)) {
                        remember();
                        ELEMS[i].show(!ELEMS[i].visible());
                    }
                }
                return true;
            }
            selected = null;
            for (Elem e : ELEMS) if (e.visible() && e.over(mx, my)) selected = e;
            if (selected != null) {
                remember();
                dragging = true;
                dx = mx - selected.x;
                dy = my - selected.y;
            }
            return true;
        }

        @Override
        public boolean mouseDragged(net.minecraft.client.gui.Click click, double offsetX, double offsetY) {
            if (!dragging) return false;
            int step = grid ? 5 : 1;
            selected.x = (int) Math.round((click.x() - dx) / step) * step;
            selected.y = (int) Math.round((click.y() - dy) / step) * step;
            return true;
        }

        @Override
        public boolean mouseReleased(net.minecraft.client.gui.Click click) {
            dragging = false;
            return true;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
            for (Elem e : ELEMS) {
                if (e.visible() && e.over(mx, my)) {
                    remember();
                    e.scale = (float) Math.max(0.5, Math.min(3, e.scale + vertical * 0.1));
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
            int k = input.key();
            if (selected != null && (k == GLFW.GLFW_KEY_DELETE || (k >= GLFW.GLFW_KEY_RIGHT && k <= GLFW.GLFW_KEY_UP))) {
                remember();
                if (k == GLFW.GLFW_KEY_DELETE) selected.show(false);
                if (k == GLFW.GLFW_KEY_LEFT) selected.x--;
                if (k == GLFW.GLFW_KEY_RIGHT) selected.x++;
                if (k == GLFW.GLFW_KEY_UP) selected.y--;
                if (k == GLFW.GLFW_KEY_DOWN) selected.y++;
                return true;
            }
            return super.keyPressed(input);
        }

        @Override
        public void removed() {
            save();
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }

    private static class Menu extends Screen {
        private static final String[] CATS = {"Combat", "Movement", "Render", "Player", "Display", "Miscellaneous"};
        private static final String[] CAT_DESC = {
                "Визуальные боевые индикаторы и эффекты",
                "Передвижение и удобство управления",
                "Мир, освещение и визуальные эффекты",
                "Косметика и информация об игроке",
                "HUD, экран и информационные панели",
                "Дополнительные настройки клиента"};
        private static final int[][] COLUMNS = {
                {12, 13, 14, 15, 27, 28, 29},
                {3, 8, 9, 11},
                {18, 19, 20, 21, 22, 23, 24, 26},
                {7, 10, 16},
                {0, 1, 2, 4, 5, 6},
                {17, 25, 30}};
        private static int cat;
        private String search = "";
        private int waitingBind = -1;

        Menu() { super(Text.literal("Shadowl Visuals")); }

        private int px() { return Math.max(8, width / 2 - 350); }
        private int py() { return Math.max(8, height / 2 - 215); }
        private int panelW() { return Math.min(700, width - 16); }
        private int panelH() { return Math.min(430, height - 16); }
        private boolean in(double mx, double my, int x, int y, int w, int h) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        private int[] visibleModules() {
            int[] source = COLUMNS[cat];
            if (search.isBlank()) return source;
            return java.util.Arrays.stream(source).filter(i ->
                    NAMES[i].toLowerCase(java.util.Locale.ROOT).contains(search.toLowerCase(java.util.Locale.ROOT)))
                    .toArray();
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            int x0 = px(), y0 = py(), w = panelW(), h = panelH();
            int side = Math.min(166, Math.max(132, w / 4));
            int contentX = x0 + side + 22;
            int contentW = w - side - 40;
            context.fill(0, 0, width, height, 0xA900050B);
            context.fill(x0 - 5, y0 - 5, x0 + w + 5, y0 + h + 5, 0x44000000);
            context.fill(x0, y0, x0 + w, y0 + h, 0xF20B111B);
            context.fill(x0, y0, x0 + w, y0 + 3, 0xFF63E7F5);
            context.fill(x0, y0 + 3, x0 + side, y0 + h, 0xF5101926);
            context.fill(x0 + side, y0 + 3, x0 + side + 1, y0 + h, 0xFF263747);

            // Brand and sidebar
            context.fill(x0 + 14, y0 + 14, x0 + 43, y0 + 43, 0xFF173A4B);
            context.drawCenteredTextWithShadow(textRenderer, font("S"), x0 + 28, y0 + 23, 0xFF63E7F5);
            context.drawTextWithShadow(textRenderer, font("SHADOWL"), x0 + 51, y0 + 16, 0xFFF2F7FC);
            context.drawTextWithShadow(textRenderer, font("VISUAL CLIENT"), x0 + 51, y0 + 30, 0xFF8295A8);
            context.drawTextWithShadow(textRenderer, font("WORKSPACE"), x0 + 15, y0 + 61, 0xFF71869B);

            String[] icons = {"⚔", "➤", "◉", "♟", "▣", "⚙"};
            for (int c = 0; c < CATS.length; c++) {
                int cy = y0 + 78 + c * 31;
                boolean selected = c == cat;
                boolean hovered = in(mouseX, mouseY, x0 + 9, cy, side - 18, 27);
                if (selected) {
                    context.fill(x0 + 9, cy, x0 + side - 9, cy + 27, 0xFF1D3948);
                    context.fill(x0 + 9, cy + 5, x0 + 12, cy + 22, 0xFF63E7F5);
                } else if (hovered) {
                    context.fill(x0 + 9, cy, x0 + side - 9, cy + 27, 0xFF1A2735);
                }
                context.drawTextWithShadow(textRenderer, font(icons[c]), x0 + 20, cy + 8,
                        selected ? 0xFF63E7F5 : 0xFF9AABBB);
                context.drawTextWithShadow(textRenderer, font(CATS[c]), x0 + 42, cy + 8,
                        selected ? 0xFFF4FAFF : 0xFFB7C3CF);
            }

            int foot = y0 + h - 78;
            context.fill(x0 + 12, foot, x0 + side - 12, foot + 1, 0xFF2A3948);
            context.drawTextWithShadow(textRenderer, font("PERSONALIZE"), x0 + 15, foot + 10, 0xFF71869B);
            int wardrobeY = foot + 25;
            context.fill(x0 + 10, wardrobeY, x0 + side - 10, wardrobeY + 22, 0xFF1C2A38);
            context.drawTextWithShadow(textRenderer, font("✦  Cosmetics"), x0 + 19, wardrobeY + 7, 0xFFDCE7F0);
            context.fill(x0 + 10, wardrobeY + 28, x0 + side - 10, wardrobeY + 50, 0xFF1C2A38);
            context.drawTextWithShadow(textRenderer, font("▦  HUD Editor"), x0 + 19, wardrobeY + 35, 0xFFDCE7F0);

            // Main header
            context.drawTextWithShadow(textRenderer, font("MODULES  /  " + CATS[cat].toUpperCase(java.util.Locale.ROOT)),
                    contentX, y0 + 15, 0xFFF2F7FC);
            context.drawTextWithShadow(textRenderer, font(CAT_DESC[cat]), contentX, y0 + 31, 0xFF8799AA);
            int active = 0;
            for (int i = 0; i < ON.length; i++) if (ON[i]) active++;
            context.fill(contentX, y0 + 49, contentX + contentW, y0 + 50, 0xFF2B3948);
            context.fill(contentX + contentW - 144, y0 + 12, contentX + contentW, y0 + 37, 0xFF172431);
            context.drawTextWithShadow(textRenderer, font("●  " + active + " ACTIVE"), contentX + contentW - 133, y0 + 20, 0xFF63E7C4);
            int sx = contentX;
            context.fill(sx, y0 + 57, sx + contentW, y0 + 82, 0xFF15212D);
            context.drawTextWithShadow(textRenderer, font("⌕"), sx + 10, y0 + 65, 0xFF63E7F5);
            context.drawTextWithShadow(textRenderer, font(search.isEmpty() ? "Search modules..." : search),
                    sx + 27, y0 + 65, 0xFFB9C6D2);

            int[] list = visibleModules();
            int gap = 10;
            int cardW = Math.max(100, (contentW - gap) / 2);
            int cardH = 56;
            int startY = y0 + 93;
            int rows = Math.max(1, (h - 126) / (cardH + 9));
            for (int r = 0; r < list.length; r++) {
                int col = r % 2, row = r / 2;
                if (row >= rows) break;
                int cx = contentX + col * (cardW + gap);
                int cy = startY + row * (cardH + 9);
                int i = list[r];
                boolean hot = in(mouseX, mouseY, cx, cy, cardW, cardH);
                context.fill(cx, cy, cx + cardW, cy + cardH, hot ? 0xFF203343 : 0xFF14212D);
                context.fill(cx, cy, cx + cardW, cy + 1, 0xFF2A3A49);
                if (ON[i]) context.fill(cx, cy + 1, cx + 3, cy + cardH, 0xFF63E7F5);
                context.drawTextWithShadow(textRenderer, font(NAMES[i]), cx + 11, cy + 10, 0xFFF0F5FA);
                String bindLabel = waitingBind == i ? "PRESS A KEY / MOUSE"
                        : BINDS[i] == 0 ? "RMB  ·  SET BIND"
                        : BINDS[i] >= 1000 ? "MOUSE " + (BINDS[i] - 999) : "KEY " + BINDS[i];
                context.drawTextWithShadow(textRenderer, font(bindLabel), cx + 11, cy + 31,
                        waitingBind == i ? 0xFF63E7F5 : 0xFF8497A9);
                int tx = cx + cardW - 43;
                context.fill(tx, cy + 20, tx + 32, cy + 36, ON[i] ? 0xFF267D80 : 0xFF354454);
                int knob = ON[i] ? tx + 19 : tx + 3;
                context.fill(knob, cy + 22, knob + 10, cy + 34, 0xFFEAF7FA);
            }

            context.fill(contentX, y0 + h - 27, x0 + w - 18, y0 + h - 26, 0xFF2A3948);
            context.drawTextWithShadow(textRenderer,
                    font("LMB  Toggle     RMB  Bind     /  Search     ESC  Close"),
                    contentX, y0 + h - 17, 0xFF8093A6);
        }

        @Override
        public boolean charTyped(net.minecraft.client.input.CharInput input) {
            int codepoint = input.codepoint();
            if (search.length() < 28 && !Character.isISOControl(codepoint)) {
                search += new String(Character.toChars(codepoint));
                return true;
            }
            return super.charTyped(input);
        }

        @Override
        public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
            if (waitingBind >= 0) {
                if (input.key() == GLFW.GLFW_KEY_ESCAPE) BINDS[waitingBind] = 0;
                else if (input.key() != GLFW.GLFW_KEY_UNKNOWN) BINDS[waitingBind] = input.key();
                waitingBind = -1;
                saveSettings();
                return true;
            }
            if (input.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
                search = search.substring(0, search.length() - 1);
                return true;
            }
            if (input.key() == GLFW.GLFW_KEY_SLASH) {
                search = "";
                return true;
            }
            return super.keyPressed(input);
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
            double mx = click.x(), my = click.y();
            if (waitingBind >= 0) {
                BINDS[waitingBind] = 1000 + click.button();
                waitingBind = -1;
                saveSettings();
                return true;
            }
            int x0 = px(), y0 = py(), w = panelW(), h = panelH();
            if (click.button() == 0) {
                for (int c = 0; c < CATS.length; c++) {
                    if (in(mx, my, x0 + 8, y0 + 76 + c * 29, 132, 25)) {
                        cat = c; search = ""; return true;
                    }
                }
                int foot = y0 + h - 76;
                if (in(mx, my, x0 + 10, foot + 27, 128, 24)) {
                    client.setScreen(new Wardrobe()); return true;
                }
                if (in(mx, my, x0 + 10, foot + 54, 128, 24)) {
                    client.setScreen(new Editor()); return true;
                }
            }
            int[] list = visibleModules();
            int cardW = Math.min(254, (w - 190) / 2), gap = 12, baseX = x0 + 166;
            for (int r = 0; r < list.length; r++) {
                int col = r % 2, row = r / 2, cx = baseX + col * (cardW + gap), cy = y0 + 58 + row * 42;
                if (cy + 36 > y0 + h - 14) break;
                if (!in(mx, my, cx, cy, cardW, 36)) continue;
                int i = list[r];
                if (click.button() == 1) { waitingBind = i; return true; }
                if (click.button() == 0) {
                    ON[i] = !ON[i];
                    if (i == 3) zoomEnabled = ON[i];
                    if (i == 8 && !ON[i]) client.options.sprintKey.setPressed(false);
                }
                return true;
            }
            int sx = x0 + w - 174;
            if (click.button() == 0 && in(mx, my, sx, y0 + 10, 158, 24)) {
                search = "";
                return true;
            }
            return true;
        }

        @Override public void removed() { save(); }
        @Override public boolean shouldPause() { return false; }
    }

    private static class Settings extends Screen {
        private final int module;

        Settings(int module) {
            super(Text.literal("Настройки"));
            this.module = module;
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            int x = width / 2 - 100, y = height / 2 - 50;
            context.fill(x, y, x + 200, y + 100, 0xF0100A1C);
            context.fill(x, y, x + 200, y + 2, 0xFF000000 | accent());
            context.drawCenteredTextWithShadow(textRenderer, font(NAMES[module]), width / 2, y + 10, 0xFFFFFFFF);
            int row = y + 30;
            for (int i = 0; i < VAL.length; i++) {
                if (SET_MODULE[i] != module) continue;
                context.drawTextWithShadow(textRenderer, font(SET_NAMES[i]), x + 8, row, 0xFFFFFFFF);
                context.drawTextWithShadow(textRenderer, font("[-]  " + String.format("%.2f", VAL[i]) + "  [+]"), x + 110, row, 0xFF000000 | accent());
                row += 20;
            }
            context.drawCenteredTextWithShadow(textRenderer, font("Esc: назад"), width / 2, y + 85, 0xFF9D8BB5);
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
            int x = width / 2 - 100, row = height / 2 - 20;
            for (int i = 0; i < VAL.length; i++) {
                if (SET_MODULE[i] != module) continue;
                if (click.y() >= row - 5 && click.y() < row + 14 && click.x() >= x + 105) {
                    float step = click.x() < x + 140 ? -LIMITS[i][2] : LIMITS[i][2];
                    VAL[i] = Math.max(LIMITS[i][0], Math.min(LIMITS[i][1], VAL[i] + step));
                    saveSettings();
                }
                row += 20;
            }
            return true;
        }

        @Override
        public void close() {
            client.setScreen(new Menu());
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }

    private static class Wardrobe extends Screen {
        private static final String[] TITLES = {"Шапки", "Крылья", "Рюкзаки"};

        Wardrobe() {
            super(Text.literal("Косметика"));
        }

        @Override
        public void init() {
            client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            for (int c = 0; c < 3; c++) {
                // columns sit at the sides so the player stays visible
                int x = c == 0 ? 8 : width - (3 - c) * 92, y = 30;
                context.drawCenteredTextWithShadow(textRenderer, font(TITLES[c]), x + 42, y, 0xFFFFFFFF);
                for (int i = 0; i < COSMETICS[c].length; i++) {
                    int row = y + 14 + i * 20;
                    context.fill(x, row, x + 84, row + 18, (int) VAL[15 + c] == i ? 0xF05B2A8C : 0xD0100A1C);
                    context.drawCenteredTextWithShadow(textRenderer, font(COSMETICS[c][i]), x + 42, row + 5, 0xFFFFFFFF);
                }
            }
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
            for (int c = 0; c < 3; c++) {
                int x = c == 0 ? 8 : width - (3 - c) * 92;
                int i = (int) Math.floor((click.y() - 44) / 20);
                if (click.x() >= x && click.x() < x + 84 && i >= 0 && i < COSMETICS[c].length) {
                    VAL[15 + c] = i;
                    saveSettings();
                    ON[10] = VAL[15] > 0;
                    ON[23] = VAL[16] > 0;
                }
            }
            return true;
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }
}