package com.pulsereports;

import com.pulsereports.gui.PulseReportsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PulseReportsClient implements ClientModInitializer {

    public static final List<ReportItem> REPORTS = new ArrayList<>();
    public static boolean autoCapture = true;
    public static boolean soundAlert = true;
    public static boolean showReasonInCard = true;
    public static boolean hideHandled = false;
    public static boolean autoCloseOnPunish = true;

    private static KeyBinding openGuiKey;

    // Парсер сообщений от плагина FunReports:
    // [Репорт] Sender -> Target | Причина: Reason (/reports)
    private static final Pattern FUN_REPORT_PATTERN = Pattern.compile(
            "\\[Репорт\\]\\s+(\\S+)\\s+(?:→|->)\\s+(\\S+)\\s*\\|\\s*Причина:\\s*(.+?)(?:\\s*\\(/reports\\))?$"
    );

    @Override
    public void onInitializeClient() {
        openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.pulsereports.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.MISC
        ));

        // Открытие GUI по нажатию Right Shift
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGuiKey.wasPressed()) {
                if (client.player != null) {
                    client.setScreen(new PulseReportsScreen());
                }
            }
        });

        // Клиентская команда /pr для быстрого доступа
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("pr")
                        .executes(ctx -> {
                            MinecraftClient.getInstance().execute(() ->
                                    MinecraftClient.getInstance().setScreen(new PulseReportsScreen())
                            );
                            return 1;
                        })
                        .then(ClientCommandManager.literal("test")
                                .executes(ctx -> {
                                    addReport("PlayerOne", "ModTester", "Читы / KillAura");
                                    addReport("Steve_PvP", "Alex228", "Оскорбления в чате");
                                    addReport("Griefer777", "Helper", "Багоюз");
                                    addReport("NoobMaster", "wes_txt", "Флуд / Спам");
                                    ctx.getSource().sendFeedback(Text.literal("§b[PulseReports] §7Добавлены тестовые репорты."));
                                    return 1;
                                }))
                        .then(ClientCommandManager.literal("clear")
                                .executes(ctx -> {
                                    REPORTS.clear();
                                    ctx.getSource().sendFeedback(Text.literal("§b[PulseReports] §7Список репортов очищен."));
                                    return 1;
                                }))
                )
        );

        // Автоматический перехват репортов из чата от серверного плагина FunReports
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!autoCapture) return;
            String plain = message.getString().replaceAll("§.", "").trim();
            Matcher matcher = FUN_REPORT_PATTERN.matcher(plain);
            if (matcher.find()) {
                String reporter = matcher.group(1);
                String target = matcher.group(2);
                String reason = matcher.group(3).trim();
                addReport(target, reporter, reason);
            }
        });
    }

    public static void addReport(String target, String reporter, String reason) {
        REPORTS.add(0, new ReportItem(target, reporter, reason, System.currentTimeMillis()));
        if (soundAlert) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                client.player.playSound(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 0.7f, 1.5f);
            }
        }
    }

    public static void sendServerCommand(String cmd) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.player.networkHandler != null) {
            String clean = cmd.startsWith("/") ? cmd.substring(1) : cmd;
            client.player.networkHandler.sendChatCommand(clean);
        }
    }

    public static class ReportItem {
        public final String target;
        public final String reporter;
        public final String reason;
        public final long createdAt;
        public boolean active = true; // true = синий тумблер ON (в работе), false = серый OFF (обработан)

        public ReportItem(String target, String reporter, String reason, long createdAt) {
            this.target = target;
            this.reporter = reporter;
            this.reason = reason;
            this.createdAt = createdAt;
        }
    }
}
