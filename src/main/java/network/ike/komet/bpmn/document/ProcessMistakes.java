/*
 * Copyright © 2026 Knowledge Graphlet / IKE Network
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package network.ike.komet.bpmn.document;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import jfx.incubator.scene.control.richtext.RichTextArea;
import jfx.incubator.scene.control.richtext.model.SimpleViewOnlyStyledModel;
import network.ike.docs.bpmn.BpmnDiagram;
import network.ike.docs.bpmn.BpmnFault;
import network.ike.docs.bpmn.BpmnFigures;
import network.ike.docs.bpmn.BpmnFixes;
import network.ike.docs.bpmn.BpmnFlowKind;
import network.ike.docs.bpmn.BpmnProblem;
import network.ike.docs.bpmn.BpmnText;
import network.ike.komet.document.StructuredBlockKind.Context;
import network.ike.komet.document.StructuredBlockKind.Source;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What is wrong with the text of a process, under its drawing: each mistake once, as text a person
 * can copy, with the changes that correct it as buttons.
 *
 * <p>A button changes the block's text and saves it as an edit of the document, as any other
 * control of a block does, so <em>Discard…</em> takes it back. Where the document cannot be
 * edited there are no buttons. A step that is not there is put back from the process in the
 * knowledge base, which still has the step's kind, name and concepts; only where the knowledge base
 * does not have it is an end offered in its place.
 *
 * <p>The steps that a person has written and the drawing does not have yet are one mistake with one
 * button, which places them and draws their arrows. What that button also corrects is not told again.
 */
final class ProcessMistakes {

    private final Source source;
    private final BpmnText.Parsed parsed;
    /** The process as the knowledge base has it; empty when it has none. */
    private final Optional<BpmnDiagram> stored;
    /** Saves the block with other content; null where the document cannot be edited. */
    private final Consumer<String> save;
    /** The text with places for the steps that have none; empty when there is no such step, or it cannot be placed or edited. */
    private final Optional<BpmnFixes.Placed> placed;
    /** What a line of the content adds to, to be the line of the file; -1 when that is not known. */
    private final int before;

    ProcessMistakes(Source source, BpmnText.Parsed parsed, Optional<BpmnDiagram> stored, Context context) {
        this.source = source;
        this.parsed = parsed;
        this.stored = stored;
        this.save = context == null || context.save() == null ? null : content -> context.save().accept(source.withContent(content));
        this.placed = save == null || parsed.problems().stream().noneMatch(problem -> problem.fault() instanceof BpmnFault.NotPlaced)
                ? Optional.empty() : BpmnFixes.place(source.content());
        this.before = context == null || context.line() == 0 ? -1 : context.line() + source.linesBeforeContent() - 1;
    }

    Node node() {
        VBox all = new VBox(10);
        all.getStyleClass().add("stamped-document-process-problems");
        boolean told = false;
        for (BpmnProblem problem : parsed.problems()) {
            if (placed.isPresent() && corrects(placed.get(), problem.fault())) {
                if (!told) {
                    told = true;
                    all.getChildren().add(new VBox(4, message(notPlaced(placed.get())), row(List.of(
                            button(placed.get().steps().size() == 1 ? "Place it in the drawing" : "Place them in the drawing", () -> placed.get().text())))));
                }
                continue;
            }
            VBox one = new VBox(4, message(words(problem)));
            if (save != null) {
                List<Node> fixes = fixes(problem.fault());
                if (!fixes.isEmpty()) {
                    one.getChildren().add(row(fixes));
                }
            }
            all.getChildren().add(one);
        }
        return all;
    }

    /** Whether placing the steps that have no place corrects a mistake too. */
    private static boolean corrects(BpmnFixes.Placed placed, BpmnFault fault) {
        return switch (fault) {
            case BpmnFault.NotPlaced step -> placed.steps().contains(step.id());
            case BpmnFault.NotDrawn arrow -> placed.flows().contains(arrow.flow());
            case BpmnFault.LeftoverPath path -> placed.gone().contains(path.flow());
            case null, default -> false;
        };
    }

    /** The steps with no place, in one sentence. */
    private String notPlaced(BpmnFixes.Placed placed) {
        List<String> names = placed.steps().stream().map(parsed.diagram()::called).toList();
        String all = names.size() == 1 ? names.getFirst()
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
        return Character.toUpperCase(all.charAt(0)) + all.substring(1) + (names.size() == 1 ? " has" : " have") + " no place in the drawing.";
    }

    /**
     * A mistake in words. One that the drawing shows, or that a button corrects, needs no line; any
     * other is corrected in the text, so it says the line as the Source view numbers it.
     */
    String words(BpmnProblem problem) {
        return switch (problem.fault()) {
            case BpmnFault.MissingStep missing -> problem.message() + stored.map(earlier -> earlier.step(missing.id()))
                    .filter(step -> !step.name().isBlank())
                    .map(step -> " In the knowledge base that step is " + stored.get().called(missing.id()) + ".").orElse("");
            case BpmnFault.LeftoverPlace place -> problem.message();
            case BpmnFault.LeftoverPath path -> problem.message();
            case BpmnFault.NotDrawn arrow when save != null && BpmnFixes.draw(source.content(), arrow).isPresent() ->
                    (arrow.flow().kind() == BpmnFlowKind.SEQUENCE ? "The arrow from " : "The message from ") + parsed.diagram().called(arrow.flow().source())
                            + " to " + parsed.diagram().called(arrow.flow().target()) + " is not in the drawing.";
            case null, default -> line(problem.line()) + problem.message();
        };
    }

    private String line(int line) {
        if (line == 0) {
            return "";
        }
        return before < 0 ? "Line " + line + " of this block: " : "Line " + (before + line) + ": ";
    }

    // ── The changes ─────────────────────────────────────────────────────────

    private List<Node> fixes(BpmnFault fault) {
        String text = source.content();
        List<Node> fixes = new ArrayList<>();
        switch (fault) {
            case BpmnFault.MissingStep missing -> missing(text, missing, fixes);
            case BpmnFault.LeftoverPlace place -> fixes.add(button("Remove it from the drawing", () -> BpmnFixes.remove(text, place)));
            case BpmnFault.LeftoverPath path -> fixes.add(button("Remove it from the drawing", () -> BpmnFixes.remove(text, path)));
            case BpmnFault.NotDrawn arrow -> BpmnFixes.draw(text, arrow).ifPresent(drawn -> fixes.add(
                    button(arrow.flow().kind() == BpmnFlowKind.SEQUENCE ? "Draw the arrow" : "Draw the message", () -> drawn)));
            case null, default -> { }
        }
        return fixes;
    }

    private void missing(String text, BpmnFault.MissingStep missing, List<Node> fixes) {
        Optional<String> back = stored.flatMap(earlier -> BpmnFixes.putBack(text, missing, earlier));
        if (back.isPresent()) {
            fixes.add(button("Put back " + stored.get().called(missing.id()), back::get));
        } else if (BpmnFixes.canAddEnd(text, missing)) {
            Button end = new Button("Add an end there\u2026");
            end.setOnAction(e -> askName(end, text, missing));
            fixes.add(end);
        }
        int count = missing.flows().size();
        String what = missing.isStep() ? "arrow" : "message";
        fixes.add(button(count == 1 ? "Remove the " + what : "Remove the " + count + " " + what + "s", () -> BpmnFixes.removeFlows(text, missing)));
        List<String> targets = BpmnFixes.targets(text, missing);
        if (!targets.isEmpty()) {
            MenuButton to = new MenuButton(missing.isStep() ? "Go to another step\u2026" : "Send to another step or pool\u2026");
            for (String target : targets) {
                MenuItem item = new MenuItem(parsed.diagram().called(target));
                item.setMnemonicParsing(false);
                item.setOnAction(e -> apply(() -> BpmnFixes.sendTo(text, missing, target)));
                to.getItems().add(item);
            }
            fixes.add(plain(to));
        }
    }

    /** Asks for the name of an end in the row of the buttons: the name it had is not known. */
    private void askName(Button asked, String text, BpmnFault.MissingStep missing) {
        FlowPane row = (FlowPane) asked.getParent();
        List<Node> buttons = List.copyOf(row.getChildren());
        TextField name = new TextField();
        name.setPrefColumnCount(24);
        Label label = new Label("Name of the end");
        label.setLabelFor(name);
        Button add = button("Add", () -> BpmnFixes.addEnd(text, missing, name.getText().strip()));
        Button cancel = new Button("Cancel");
        cancel.setOnAction(e -> row.getChildren().setAll(buttons));
        name.setOnAction(e -> add.fire());
        name.addEventHandler(KeyEvent.KEY_PRESSED, key -> {
            if (key.getCode() == KeyCode.ESCAPE) {
                row.getChildren().setAll(buttons);
                key.consume();
            }
        });
        row.getChildren().setAll(label, name, add, cancel);
        name.requestFocus();
    }

    private Button button(String words, Supplier<String> changed) {
        Button button = new Button(words);
        button.setOnAction(e -> apply(changed));
        return plain(button);
    }

    /** A button whose words are as they are: an underscore in the name of a step marks no key. */
    private static <B extends ButtonBase> B plain(B button) {
        button.setMnemonicParsing(false);
        return button;
    }

    private void apply(Supplier<String> changed) {
        save.accept(changed.get());
    }

    private static FlowPane row(List<Node> fixes) {
        FlowPane row = new FlowPane(6, 6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("stamped-document-process-fixes");
        row.getChildren().setAll(fixes);
        return row;
    }

    /** As the text of the document: with no frame, also while it has the focus. */
    private static final String NO_FRAME = "-fx-background-color: transparent; -fx-background-insets: 0;";

    /** A mistake, with a line at its side as well as its words, so that it is not taken for text of the document. */
    private static Node message(String words) {
        RichTextArea text = text(words, "-fx-text-base-color");
        text.setContentPadding(new Insets(4, 8, 4, 10));
        text.setStyle(NO_FRAME + "-fx-border-color: transparent transparent transparent " + BpmnFigures.WRONG + "; -fx-border-width: 0 0 0 3;");
        text.getStyleClass().add("stamped-document-process-problem");
        return text;
    }

    /** Text under a drawing that is no mistake, in the quieter colour. */
    static Node plainText(String words) {
        RichTextArea text = text(words, "derive(-fx-text-base-color, 35%)");
        text.setContentPadding(new Insets(2, 0, 2, 0));
        text.setStyle(NO_FRAME);
        text.getStyleClass().add("stamped-document-process-standing");
        return text;
    }

    /** Words in the control in which Komet shows every text that is only read: they are selected and copied, and it is as high as its lines. */
    private static RichTextArea text(String words, String colour) {
        SimpleViewOnlyStyledModel model = new SimpleViewOnlyStyledModel();
        model.addWithInlineAndStyleNames(words, "-fx-fill: " + colour + ";");
        RichTextArea text = new RichTextArea(model);
        text.setEditable(false);
        text.setWrapText(true);
        text.setUseContentHeight(true);
        text.setHighlightCurrentParagraph(false);
        text.sceneProperty().subscribe(scene -> {
            if (scene == null) {
                text.clearSelection();                           // one held off a window fails every layout of the control
            }
        });
        return text;
    }
}
