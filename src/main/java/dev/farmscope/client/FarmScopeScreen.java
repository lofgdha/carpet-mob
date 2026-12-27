package dev.farmscope.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.widget.ExtendedSlider;

/**
 * Everything the chat commands do, as buttons. Buttons send the ordinary commands, so the server still
 * checks permissions. The menu closes afterwards because answers arrive in chat (and singleplayer is paused here).
 */
final class FarmScopeScreen extends Screen {
    private static final int WIDTH = 316;
    private static final int GAP = 4;
    private static final int ROW = 23;

    // Remembered while the game runs, so the menu reopens as it was left.
    private static String farmName = "farm";
    private static int farmRadius = 32;

    private final Screen parent;
    private final List<Button> farmButtons = new ArrayList<>();

    FarmScopeScreen(Screen parent) {
        super(Component.literal("FarmScope"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        farmButtons.clear();
        int y = Math.max(20, (this.height - 8 * ROW) / 2);

        this.addRenderableWidget(Button.builder(windowLabel(), button -> {
            ClientConfig.WINDOW.set(ClientConfig.WINDOW.get().next());
            ClientConfig.WINDOW.save();
            button.setMessage(windowLabel());
        }).bounds(x(0, 2), y, w(2), 20).tooltip(tip("Окно со списком сущностей вокруг вас")).build());
        this.addRenderableWidget(new ExtendedSlider(x(1, 2), y, w(2), 20, Component.literal("Радиус окна: "),
                Component.literal(""), 1, ClientConfig.MAX_RADIUS, ClientConfig.RADIUS.get(), 1, 0, true) {
            @Override
            protected void applyValue() {
                ClientConfig.RADIUS.set(this.getValueInt());
            }
        });

        y += ROW;
        command(0, 4, y, "HUD: хотбар", "TPS, MSPT и мобкап над хотбаром", () -> "hud bar");
        command(1, 4, y, "HUD: Tab", "То же в списке игроков, для сервера", () -> "hud tab");
        command(2, 4, y, "HUD: голем", "Страх, сон и КД жителей над хотбаром", () -> "hud golems");
        command(3, 4, y, "HUD: выкл", "Убрать показатели", () -> "hud off");

        y += ROW;
        command(0, 4, y, "TPS", "Скорость сервера и нагрузка", () -> "tps");
        command(1, 4, y, "Мобкап", "Заполненность лимита мобов", () -> "mobcap");
        command(2, 4, y, "Кто в нём", "Какие монстры занимают лимит", () -> "mobcap list monster");
        command(3, 4, y, "Сущности", "Сводка в чат, радиус как у окна", () -> "entities " + ClientConfig.RADIUS.get());

        y += ROW;
        EditBox name = new EditBox(this.font, x(0, 2), y, w(2), 20, Component.literal("Имя фермы"));
        name.setMaxLength(32);
        name.setValue(farmName);
        name.setTooltip(tip("Имя фермы: латиница, цифры, _ - . +"));
        this.addRenderableWidget(name);
        this.addRenderableWidget(new ExtendedSlider(x(1, 2), y, w(2), 20, Component.literal("Радиус фермы: "),
                Component.literal(""), 1, 256, farmRadius, 1, 0, true) {
            @Override
            protected void applyValue() {
                farmRadius = this.getValueInt();
            }
        });

        y += ROW;
        farm(0, 4, y, "Начать", "Замер вокруг вас. Замер с тем же именем начнётся заново", () -> "farm start " + farmName + " " + farmRadius);
        farm(1, 4, y, "Отчёт", "Показать результат", () -> "farm report " + farmName);
        farm(2, 4, y, "Сброс", "Начать заново в той же зоне", () -> "farm reset " + farmName);
        farm(3, 4, y, "Стоп", "Остановить и показать отчёт", () -> "farm stop " + farmName);

        y += ROW;
        farm(0, 3, y, "Удалить замер", "Убрать ферму с этим именем из списка", () -> "farm remove " + farmName);
        command(1, 3, y, "Список ферм", "Все замеры", () -> "farm");
        command(2, 3, y, "Големы", "Ферма железа: спавнят ли жители големов и что мешает", () -> "golems");

        y += ROW;
        command(0, 4, y, "Счёт: вкл", "ВНИМАНИЕ: воронки, направленные в шерсть, будут уничтожать предметы. Нужны права оператора",
                () -> "counter on");
        command(1, 4, y, "Счёт: выкл", "Шерсть снова обычная", () -> "counter off");
        command(2, 4, y, "Показать", "Показать счётчики", () -> "counter");
        command(3, 4, y, "Обнулить", "Сбросить все счётчики", () -> "counter reset");

        y += ROW;
        command(0, 2, y, "Справка", "Справка в чате", () -> "farmscope help");
        this.addRenderableWidget(Button.builder(Component.literal("Готово"), button -> this.onClose())
                .bounds(x(1, 2), y, w(2), 20).build());

        name.setResponder(value -> {
            boolean valid = value.matches("[A-Za-z0-9_.+-]+");
            if (valid) {
                farmName = value;
            }
            farmButtons.forEach(button -> button.active = valid);
        });
    }

    private static Component windowLabel() {
        return Component.literal("Окно сущностей: " + ClientConfig.WINDOW.get().label);
    }

    private static Tooltip tip(String text) {
        return Tooltip.create(Component.literal(text));
    }

    private static int w(int columns) {
        return (WIDTH - GAP * (columns - 1)) / columns;
    }

    private int x(int column, int columns) {
        return (this.width - WIDTH) / 2 + column * (w(columns) + GAP);
    }

    private Button command(int column, int columns, int y, String label, String tooltip, Supplier<String> command) {
        return this.addRenderableWidget(Button.builder(Component.literal(label), button -> {
            var player = this.minecraft.player;
            this.minecraft.gui.setScreen(null);
            if (player != null) {
                player.connection.sendCommand(command.get());
            }
        }).bounds(x(column, columns), y, w(columns), 20).tooltip(tip(tooltip)).build());
    }

    private void farm(int column, int columns, int y, String label, String tooltip, Supplier<String> command) {
        farmButtons.add(command(column, columns, y, label, tooltip, command));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, 7, 0xFFFFFFFF);
    }

    @Override
    public void removed() {
        // The slider changes the value on every pixel; write the file once.
        ClientConfig.RADIUS.save();
        super.removed();
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }
}
