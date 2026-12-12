package com.digitallib;

import com.digitallib.manager.index.EntityReferences;
import com.digitallib.model.entity.Genero;
import com.digitallib.model.entity.Pessoa;
import com.digitallib.search.PessoaFilter;
import com.digitallib.search.TextNormalizer;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;

/**
 * The Pessoas filter panel: gender, birth and death years, alive in a year, birthplace and the
 * role the person has in documents. Counts beside each option say how many people that option
 * would give with the other filters as they are.
 */
class PessoaFilterPanel extends VBox {

    /** Roles a person can have; LUGAR_PUBLICACAO is for places. */
    private static final List<EntityReferences.Role> PERSON_ROLES = List.of(
            EntityReferences.Role.AUTOR, EntityReferences.Role.AUTOR_PUBLICACAO, EntityReferences.Role.CITACAO);

    private final Map<Genero, CheckBox> generoBoxes = new EnumMap<>(Genero.class);
    private final Map<EntityReferences.Role, CheckBox> papelBoxes = new EnumMap<>(EntityReferences.Role.class);
    private final TextField nascDe = yearField("nascDe");
    private final TextField nascAte = yearField("nascAte");
    private final TextField obitoDe = yearField("obitoDe");
    private final TextField obitoAte = yearField("obitoAte");
    private final TextField vivaEm = yearField("vivaEm");
    private final MenuButton localMenu = new MenuButton("Escolher local…");
    /** Chosen birthplaces: normalized form → spelling shown. */
    private final Map<String, String> locais = new LinkedHashMap<>();

    private Runnable onChange = () -> { };
    private List<Pessoa> people = List.of();
    private EntityReferences refs = EntityReferences.empty();
    private boolean loading;

    PessoaFilterPanel() {
        setSpacing(16);
        setPadding(new Insets(10, 12, 10, 12));
        getStyleClass().add("filter-panel");
        setPrefWidth(230);
        setMinWidth(210);

        Button clear = new Button("Limpar");
        clear.getStyleClass().add("link-button");
        clear.setOnAction(e -> clearAll());
        Label title = new Label("Filtros");
        title.getStyleClass().add("subsection-header");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox header = new HBox(title, gap, clear);

        VBox generos = section("Gênero");
        for (Genero g : Genero.values()) {
            CheckBox box = new CheckBox(g.toString());
            box.selectedProperty().addListener((obs, o, n) -> changed());
            generoBoxes.put(g, box);
            generos.getChildren().add(box);
        }

        VBox nascimento = section("Nascimento");
        nascimento.getChildren().add(yearRange(nascDe, nascAte));
        VBox obito = section("Óbito");
        obito.getChildren().add(yearRange(obitoDe, obitoAte));

        VBox viva = section("Viva no ano");
        Label vivaHint = new Label("Nasceu até esse ano e não morreu antes dele.");
        vivaHint.getStyleClass().addAll("muted", "small");
        vivaHint.setWrapText(true);
        viva.getChildren().addAll(vivaEm, vivaHint);

        VBox local = section("Local de nascimento");
        localMenu.setMaxWidth(Double.MAX_VALUE);
        local.getChildren().add(localMenu);

        VBox papeis = section("Aparece nos documentos como");
        for (EntityReferences.Role r : PERSON_ROLES) {
            CheckBox box = new CheckBox(roleLabel(r));
            box.selectedProperty().addListener((obs, o, n) -> changed());
            papelBoxes.put(r, box);
            papeis.getChildren().add(box);
        }

        getChildren().addAll(header, generos, nascimento, obito, viva, local, papeis);
    }

    void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    /** The people and references the counts and the birthplace list are taken from. */
    void setData(List<Pessoa> people, EntityReferences refs) {
        this.people = List.copyOf(people);
        this.refs = refs;
        refreshCounts();
    }

    /** The filter the panel shows. Year fields that can't be read are ignored (and shown in red). */
    PessoaFilter filter() {
        Set<Genero> g = new LinkedHashSet<>();
        generoBoxes.forEach((k, box) -> { if (box.isSelected()) g.add(k); });
        Set<EntityReferences.Role> p = new LinkedHashSet<>();
        papelBoxes.forEach((k, box) -> { if (box.isSelected()) p.add(k); });
        return new PessoaFilter(g, year(nascDe), year(nascAte), year(obitoDe), year(obitoAte), year(vivaEm),
                locais.keySet(), p);
    }

    /** One (label, remove action) per active filter, for the tags above the table. */
    void forEachActive(BiConsumer<String, Runnable> chip) {
        List<String> gs = new ArrayList<>();
        generoBoxes.forEach((k, box) -> { if (box.isSelected()) gs.add(k.toString()); });
        if (!gs.isEmpty()) chip.accept(String.join(" ou ", gs), () -> generoBoxes.values().forEach(b -> b.setSelected(false)));
        String nasc = range(nascDe, nascAte);
        if (nasc != null) chip.accept("Nascimento " + nasc, () -> clearFields(nascDe, nascAte));
        String obt = range(obitoDe, obitoAte);
        if (obt != null) chip.accept("Óbito " + obt, () -> clearFields(obitoDe, obitoAte));
        if (year(vivaEm) != null) chip.accept("Viva em " + year(vivaEm), vivaEm::clear);
        if (!locais.isEmpty()) chip.accept("Local: " + String.join(", ", locais.values()), () -> {
            locais.clear();
            changed();
        });
        List<String> ps = new ArrayList<>();
        papelBoxes.forEach((k, box) -> { if (box.isSelected()) ps.add(roleLabel(k)); });
        if (!ps.isEmpty()) chip.accept("Como " + String.join(" ou ", ps).toLowerCase(), () -> papelBoxes.values().forEach(b -> b.setSelected(false)));
    }

    void clearAll() {
        loading = true;
        generoBoxes.values().forEach(b -> b.setSelected(false));
        papelBoxes.values().forEach(b -> b.setSelected(false));
        for (TextField f : List.of(nascDe, nascAte, obitoDe, obitoAte, vivaEm)) f.clear();
        locais.clear();
        loading = false;
        changed();
    }

    // ── Internals ───────────────────────────────────────────────────────────

    private void changed() {
        if (loading) return;
        refreshCounts();
        onChange.run();
    }

    /** Counts per option, each with every other facet applied, and the birthplace menu. */
    private void refreshCounts() {
        PessoaFilter f = filter();
        PessoaFilter noGenero = f.withoutGeneros();
        Map<Genero, Integer> byGenero = new EnumMap<>(Genero.class);
        PessoaFilter noPapel = f.withoutPapeis();
        Map<EntityReferences.Role, Integer> byPapel = new EnumMap<>(EntityReferences.Role.class);
        PessoaFilter noLocal = f.withoutLocais();
        Map<String, Integer> byLocal = new TreeMap<>();
        Map<String, String> localSpelling = new LinkedHashMap<>();
        for (Pessoa p : people) {
            if (noGenero.test(p, refs)) {
                byGenero.merge(p.getGenero() == null ? Genero.NAO_DEFINIDO : p.getGenero(), 1, Integer::sum);
            }
            if (noPapel.test(p, refs)) {
                refs.referencesTo(p.getId()).stream().map(EntityReferences.Reference::role).distinct()
                        .forEach(r -> byPapel.merge(r, 1, Integer::sum));
            }
            String local = p.getLocalNascimento();
            if (local != null && !local.isBlank() && noLocal.test(p, refs)) {
                String key = TextNormalizer.normalize(local);
                byLocal.merge(key, 1, Integer::sum);
                localSpelling.putIfAbsent(key, local.trim());
            }
        }
        generoBoxes.forEach((g, box) -> box.setText(g + "  (" + byGenero.getOrDefault(g, 0) + ")"));
        papelBoxes.forEach((r, box) -> box.setText(roleLabel(r) + "  (" + byPapel.getOrDefault(r, 0) + ")"));

        localMenu.getItems().clear();
        localSpelling.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(EntityBrowserController.COLLATOR::compare))
                .forEach(e -> {
                    CheckMenuItem item = new CheckMenuItem(e.getValue() + "  (" + byLocal.get(e.getKey()) + ")");
                    item.setSelected(locais.containsKey(e.getKey()));
                    item.setOnAction(ev -> {
                        if (item.isSelected()) locais.put(e.getKey(), e.getValue());
                        else locais.remove(e.getKey());
                        changed();
                    });
                    localMenu.getItems().add(item);
                });
        // A chosen place no one matches any more stays listed, so it can still be unticked
        locais.forEach((key, label) -> {
            if (!localSpelling.containsKey(key)) {
                CheckMenuItem item = new CheckMenuItem(label + "  (0)");
                item.setSelected(true);
                item.setOnAction(ev -> {
                    locais.remove(key);
                    changed();
                });
                localMenu.getItems().add(item);
            }
        });
        localMenu.setDisable(localMenu.getItems().isEmpty());
        localMenu.setText(locais.isEmpty() ? "Escolher local…" : locais.size() + (locais.size() == 1 ? " local" : " locais"));
    }

    /** "Citado(a) em" reads as a role without its "em". */
    private static String roleLabel(EntityReferences.Role r) {
        return r.getLabel().replace(" em", "");
    }

    private TextField yearField(String id) {
        TextField f = new TextField();
        f.setId(id);
        f.setPromptText("aaaa");
        f.setPrefColumnCount(5);
        f.textProperty().addListener((obs, o, n) -> {
            f.getStyleClass().remove("invalid");
            if (!n.isBlank() && year(f) == null) f.getStyleClass().add("invalid");
            changed();
        });
        return f;
    }

    private static Integer year(TextField f) {
        String t = f.getText() == null ? "" : f.getText().trim();
        return t.matches("\\d{3,4}") ? Integer.valueOf(t) : null;
    }

    private static String range(TextField from, TextField to) {
        Integer a = year(from);
        Integer b = year(to);
        if (a == null && b == null) return null;
        if (a != null && b != null) return a + "–" + b;
        return a != null ? "desde " + a : "até " + b;
    }

    private void clearFields(TextField... fields) {
        loading = true;
        for (TextField f : fields) f.clear();
        loading = false;
        changed();
    }

    private static Node yearRange(TextField from, TextField to) {
        Label ate = new Label("até");
        ate.getStyleClass().add("muted");
        HBox.setHgrow(from, Priority.ALWAYS);
        HBox.setHgrow(to, Priority.ALWAYS);
        HBox box = new HBox(6, from, ate, to);
        box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return box;
    }

    private static VBox section(String title) {
        Label label = new Label(title);
        label.getStyleClass().add("filter-section-title");
        return new VBox(6, label);
    }
}
