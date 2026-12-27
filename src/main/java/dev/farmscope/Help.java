package dev.farmscope;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** In-game help. Commands are clickable: a click puts them into the chat box, nothing runs by itself. */
final class Help {
    /** With a command: a clickable example. Without one: plain text. */
    private record Line(String command, String text) {}

    private record Topic(String title, List<Line> lines) {}

    private static final Map<String, Topic> TOPICS = new LinkedHashMap<>();

    static {
        topic("tps", "Скорость сервера",
                cmd("/tps", "TPS, время тика и нагрузка по измерениям"),
                text("TPS 20 — норма. MSPT — сколько мс занимает тик, больше 50 — лаги."));
        topic("mobcap", "Лимит мобов",
                cmd("/mobcap", "заполненность в текущем измерении"),
                cmd("/mobcap all", "во всех измерениях"),
                cmd("/mobcap list monster", "какие мобы занимают лимит"),
                text("Красный цвет — лимит заполнен, новые мобы этой категории не появляются."));
        topic("hud", "Показатели на экране",
                cmd("/hud bar", "строка над хотбаром"),
                cmd("/hud tab", "в списке игроков (Tab), подробнее"),
                cmd("/hud off", "выключить"));
        topic("entities", "Сущности вокруг",
                cmd("/entities 32", "сводка в радиусе 32 блоков"),
                text("Зажмите Tab — такая же сводка появится окном слева вверху."),
                text("Режим окна и радиус: Esc → FarmScope."));
        topic("golems", "Почему (не) спавнятся големы",
                cmd("/golems", "жители вокруг: страх, сон, КД и что мешает"),
                cmd("/hud golems", "то же одной строкой на экране"),
                text("Нужны 3 жителя рядом: выспались за 20 минут, не видели голема 30 секунд, и кто-то напуган."),
                text("Напуганный житель пробует призвать голема каждые 5 секунд."));
        topic("farm", "Замер фермы (предметы не пропадают)",
                cmd("/farm start test 32", "начать замер в радиусе 32 блоков от вас"),
                cmd("/farm area test ", "начать замер между двумя точками: x y z x y z"),
                cmd("/farm report test", "отчёт"),
                cmd("/farm reset test", "начать заново"),
                cmd("/farm stop test", "остановить и показать отчёт"),
                cmd("/farm remove test", "удалить замер"),
                cmd("/farm", "список замеров"),
                text("test — это имя, придумайте своё латиницей. Считается только то, что выпало в мир."));
        topic("counter", "Счётчик через воронку в шерсть",
                cmd("/counter on", "включить (нужны права оператора)"),
                cmd("/counter", "показать все счётчики"),
                cmd("/counter red", "показать счётчик красной шерсти"),
                cmd("/counter reset", "сбросить все"),
                cmd("/counter off", "выключить"),
                warning("Внимание: воронка, направленная в шерсть, УНИЧТОЖАЕТ предметы!"));
        topic("iron", "Пример: ферма железа",
                cmd("/farm start iron 32", "встаньте в центр фермы и введите"),
                cmd("/golems", "проверить жителей: страх, сон, КД"),
                cmd("/farm report iron", "через 20–30 минут"),
                text("Смотрите строку железного слитка. Спавн и смерти големов должны быть почти равны."));
        topic("gunpowder", "Пример: ферма пороха",
                cmd("/farm area gunpowder ", "две противоположные точки фермы: x y z x y z"),
                cmd("/farm start gunpowder 32", "или так, если вы стоите внутри фермы"),
                cmd("/farm report gunpowder", "через 10–15 минут на точке АФК"),
                cmd("/mobcap list monster", "кто занимает лимит, если криперов мало"),
                text("Радиус считается от вас. Если точка АФК далеко от фермы, берите /farm area."),
                text("В зону должны попасть и платформы спавна, и место убийства."));
        topic("portal", "Пример: ферма на порталах",
                cmd("/farm start spawn 32", "у места появления мобов"),
                cmd("/farm start kill 32", "у места убийства, в другом измерении"),
                text("В отчёте kill строка «Спавн мобов» — это прибывшие через портал."),
                text("Производительность смотрите по предметам в отчёте kill."));
    }

    private Help() {}

    static Set<String> topics() {
        return TOPICS.keySet();
    }

    static List<Component> index() {
        List<Component> lines = new ArrayList<>();
        lines.add(Text.title("FarmScope — справка").append(Text.gray(" (нажмите на раздел)")));
        TOPICS.forEach((name, topic) -> lines.add(command("/farmscope help " + name, name)
                .append(Text.gray(" — " + topic.title()))));
        return lines;
    }

    static List<Component> show(String name) {
        Topic topic = TOPICS.get(name);
        List<Component> lines = new ArrayList<>();
        lines.add(Text.title(topic.title()));
        for (Line line : topic.lines()) {
            lines.add(line.command().isEmpty()
                    ? Text.of(line.text(), line.text().startsWith("Внимание") ? ChatFormatting.RED : ChatFormatting.GRAY)
                    : command(line.command(), line.command().strip()).append(Text.gray(" — " + line.text())));
        }
        return lines;
    }

    private static MutableComponent command(String command, String label) {
        // The style is set on a child so that text appended by callers is not clickable.
        return Component.empty().append(Component.literal(label).withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.SuggestCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Нажмите, чтобы вставить в чат: " + command)))));
    }

    private static void topic(String name, String title, Line... lines) {
        TOPICS.put(name, new Topic(title, List.of(lines)));
    }

    private static Line cmd(String command, String text) {
        return new Line(command, text);
    }

    private static Line text(String text) {
        return new Line("", text);
    }

    private static Line warning(String text) {
        return new Line("", text);
    }
}
