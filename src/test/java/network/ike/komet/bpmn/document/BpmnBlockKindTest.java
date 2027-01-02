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

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.transform.Transform;
import jfx.incubator.scene.control.richtext.RichTextArea;
import javafx.stage.Stage;
import network.ike.docs.bpmn.BpmnBounds;
import network.ike.docs.bpmn.BpmnText;
import network.ike.komet.document.BlockContext;
import network.ike.komet.document.DecisionFigure;
import network.ike.komet.document.StructuredBlockKind;
import network.ike.komet.document.StructuredBlockKind.Context;
import network.ike.komet.document.StructuredBlockKind.Named;
import network.ike.komet.document.StructuredBlockKind.Source;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The block of a process in a document: the surface finds the kind, its drawing has every name of
 * the text where a reader looks for it, and a text with something wrong says what. A picture of each
 * drawing is written to {@code target/pictures}, for a person to look at.
 */
class BpmnBlockKindTest {

    private final BpmnBlockKind kind = new BpmnBlockKind();

    @BeforeAll
    static void startToolkit() throws Exception {
        HeadlessFx.select();
        FutureTask<Void> started = new FutureTask<>(() -> null);
        try {
            Platform.startup(started);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(started);
        }
        started.get(30, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    private static Source block(String resource) {
        return Source.of("[bpmn, id=a-process]\n----\n" + text(resource) + "----");
    }

    private static String text(String resource) {
        try (InputStream in = BpmnBlockKindTest.class.getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Text> texts(Node node) {
        List<Text> texts = new ArrayList<>();
        if (node instanceof Text text) {
            texts.add(text);
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> texts.addAll(texts(child)));
        }
        return texts;
    }

    /** Shows the block in a window of a width, as a card shows it, and keeps a picture of it. */
    private Node shown(Source source, double width, String picture) throws Exception {
        return shown(source, null, width, picture);
    }

    private Node shown(Source source, Context context, double width, String picture) throws Exception {
        Stage[] stage = new Stage[1];
        Node node = onFx(() -> {
            Node view = kind.view(source, context);
            VBox page = new VBox(view);
            page.setStyle("-fx-padding: 12; -fx-background-color: white;");
            stage[0] = new Stage();
            stage[0].setScene(new Scene(page, width, 700));
            stage[0].show();
            return view;
        });
        for (int pulse = 0; pulse < 5; pulse++) {
            Thread.sleep(40);
            onFx(() -> null);
        }
        WritableImage image = onFx(() -> {
            SnapshotParameters twice = new SnapshotParameters();
            twice.setTransform(Transform.scale(2, 2));
            WritableImage taken = node.snapshot(twice, null);
            stage[0].hide();
            return taken;
        });
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        int[] pixels = new int[w * h];
        image.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixels, 0, w);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, pixels, 0, w);
        Path folder = Files.createDirectories(Path.of("target", "pictures"));
        ImageIO.write(out, "png", folder.resolve(picture + ".png").toFile());
        return node;
    }

    @Test
    void theSurfaceFindsTheKind() {
        assertTrue(ServiceLoader.load(StructuredBlockKind.class).stream().anyMatch(found -> found.type() == BpmnBlockKind.class));
        assertEquals("bpmn", kind.style());
    }

    @Test
    void theReviewIsDrawnWithItsWaysNamed() throws Exception {
        Node node = shown(block("/review.txt"), 840, "review");
        List<String> words = texts(node).stream().map(Text::getText).toList();
        for (String expected : List.of("Review", "Accept", "Send back", "Hand in", "Accepted")) {
            assertTrue(words.contains(expected), expected + " is not among " + words);
        }
    }

    @Test
    void theNameOfAPoolReadsUpwardInsideThePool() throws Exception {
        Node node = shown(block("/review.txt"), 840, "review-pool");
        Text name = texts(node).stream().filter(text -> text.getText().equals("Review")).findFirst().orElseThrow();
        var bounds = onFx(() -> name.getParent().getParent().sceneToLocal(name.localToScene(name.getLayoutBounds())));
        assertTrue(bounds.getHeight() > bounds.getWidth(), "the line is turned: " + bounds);
        assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= 30, "it stands in the band at the left: " + bounds);
        assertEquals(kind.figures(block("/review.txt"), null).getFirst().height() / 2, bounds.getCenterY(), 2,
                "it is centred on the pool, which is the whole drawing");
    }

    @Test
    void aProcessWiderThanItsColumnIsScaledDownToIt() throws Exception {
        Node node = shown(block("/first-set.txt"), 624, "first-set");
        double width = node.getBoundsInParent().getWidth();
        assertTrue(width <= 600.5, "the drawing is " + width + " wide in a column of 600");
    }

    @Test
    void aPageDrawsTheSameFigureAndAUnsoundTextPrintsAsItsSource() {
        List<DecisionFigure> figures = kind.figures(block("/first-set.txt"), null);
        assertEquals(1, figures.size());
        assertEquals("bpmn-diagram", figures.getFirst().role());
        assertEquals(List.of(), kind.figures(Source.of("[bpmn]\n----\nnothing of a process\n----"), null));
    }

    @Test
    void aTextWithSomethingWrongSaysWhatUnderTheDrawing() throws Exception {
        String text = text("/review.txt").replace("if chosen", "if the reviewer agrees");
        Node node = shown(Source.of("[bpmn]\n----\n" + text + "----"), 840, "review-with-a-problem");
        assertEquals(List.of("Line 10 of this block: \"the reviewer agrees\" is not a condition that a program can check. "
                + "After if stands chosen, or step done fewer than number times."), told(node));
        assertEquals(2, ((VBox) node).getChildren().size(), "what can be read is drawn");
        assertEquals(List.of(), buttons(node), "no change of the text corrects it");
    }

    // ── A mistake, and what a person can do about it ─────────────────────────

    private static <N extends Node> List<N> all(Node node, Class<N> type) {
        List<N> found = new ArrayList<>();
        if (type.isInstance(node)) {
            found.add(type.cast(node));
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> found.addAll(all(child, type)));
        }
        return found;
    }

    private static List<String> told(Node node) {
        return all(node, RichTextArea.class).stream().map(area -> area.getModel().getPlainText(0)).toList();
    }

    private static List<String> buttons(Node node) {
        return all(node, ButtonBase.class).stream().map(ButtonBase::getText).toList();
    }

    private static ButtonBase button(Node node, String words) {
        return all(node, ButtonBase.class).stream().filter(button -> button.getText().equals(words)).findFirst()
                .orElseThrow(() -> new AssertionError("no button " + words + " among " + buttons(node)));
    }

    /** The trial process after a person deleted the line of its last step, in a block that begins on line 7 of its file. */
    private static final String DELETED = text("/review.txt").replaceFirst("(?m)^ *end stopped:.*\\n", "");

    private static Source block7(String text) {
        return Source.of(".The review\n[bpmn, id=a-process]\n----\n" + text.stripTrailing() + "\n----");
    }

    private static Context editable(List<String> saved) {
        return new Context(null, new BlockContext(), 14, saved::add).about(1, 7);
    }

    private static String saved(List<String> saved) {
        assertEquals(1, saved.size());
        assertTrue(saved.getFirst().startsWith(".The review\n[bpmn, id=a-process]\n----\n"), saved.getFirst());
        return Source.of(saved.getFirst()).content();
    }

    @Test
    void aDeletedStepIsToldOnceWithTheChangesThatCorrectIt() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(DELETED), editable(saved), 840, "a-step-that-is-not-there");
        assertEquals(List.of("The arrow from \u201cIs a round left?\u201d goes to a step that is not there: stopped."), told(node));
        assertEquals(List.of("Add an end there\u2026", "Remove the arrow", "Go to another step\u2026"), buttons(node));
        assertTrue(texts(node).stream().map(Text::getText).toList().containsAll(List.of("?", "missing")), "the drawing marks the place");
        RichTextArea message = all(node, RichTextArea.class).getFirst();
        assertTrue(message.getHeight() < 50, "a message of one line is one line high: " + message.getHeight());
        assertEquals(List.of(), all(message, ScrollBar.class).stream().filter(Node::isVisible).toList());
    }

    @Test
    void theArrowIsRemovedAndTheDecisionThatIsLeftWithOneWaySaysSo() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(DELETED), editable(saved), 840, "a-step-that-is-not-there");
        onFx(() -> {
            button(node, "Remove the arrow").fire();
            return null;
        });
        BpmnText.Parsed after = BpmnText.read(saved(saved));
        assertTrue(after.sound(), after.problems().toString());
        String said = "The only arrow from \u201cIs a round left?\u201d has a condition. The process does not say what happens when it "
                + "does not hold.";
        assertEquals(said, BpmnBlockKind.standing(after, null).words());
        // in a narrow card the whole sentence shows, on as many lines as it needs
        Node narrow = shown(block7(saved(saved)), editable(new ArrayList<>()), 380, "a-decision-with-one-way-out");
        assertEquals(List.of(said), told(narrow));
        RichTextArea sentence = all(narrow, RichTextArea.class).getFirst();
        assertTrue(sentence.getHeight() > 25 && sentence.getHeight() < 70, "two or three lines high: " + sentence.getHeight());
        assertEquals(List.of(), all(narrow, ScrollBar.class).stream().filter(Node::isVisible).toList(), "nothing of it is out of sight");
    }

    @Test
    void anEndGetsItsNameInTheRowOfTheButtons() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(DELETED), editable(saved), 840, "a-step-that-is-not-there");
        onFx(() -> {
            button(node, "Add an end there\u2026").fire();
            return null;
        });
        assertEquals(List.of("Add", "Cancel"), buttons(node));
        onFx(() -> {
            all(node, TextField.class).getFirst().setText("Given up");
            button(node, "Add").fire();
            return null;
        });
        BpmnText.Parsed after = BpmnText.read(saved(saved));
        assertTrue(after.sound(), after.problems().toString());
        assertEquals("Given up", after.diagram().step("stopped").name());
    }

    @Test
    void cancelBringsTheButtonsBackAndSavesNothing() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(DELETED), editable(saved), 840, "a-step-that-is-not-there");
        onFx(() -> {
            button(node, "Add an end there\u2026").fire();
            button(node, "Cancel").fire();
            return null;
        });
        assertEquals(List.of("Add an end there\u2026", "Remove the arrow", "Go to another step\u2026"), buttons(node));
        assertEquals(List.of(), saved);
    }

    @Test
    void theArrowGoesToAnotherStepByItsName() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(DELETED), editable(saved), 840, "a-step-that-is-not-there");
        MenuButton to = (MenuButton) button(node, "Go to another step\u2026");
        assertEquals(List.of("\u201cReviewer decides\u201d", "\u201cAccepted\u201d"), to.getItems().stream().map(MenuItem::getText).toList());
        onFx(() -> {
            to.getItems().getLast().fire();
            return null;
        });
        assertTrue(BpmnText.read(saved(saved)).sound());
        shown(block7(saved(saved)), editable(new ArrayList<>()), 840, "the-arrow-to-another-step");
    }

    @Test
    void aLineIsTheOneOfTheSourceView() throws Exception {
        String text = text("/review.txt").replace("if chosen", "if the reviewer agrees");
        int inText = text.lines().toList().indexOf(text.lines().filter(line -> line.contains("the reviewer agrees")).findFirst().orElseThrow());
        Node node = shown(block7(text), editable(new ArrayList<>()), 840, "review-with-a-problem-in-a-file");
        // line 7 is the title, 8 the attribute line, 9 the fence, 10 the first line of the text
        assertTrue(told(node).getFirst().startsWith("Line " + (10 + inText) + ": "), told(node).getFirst());
    }

    @Test
    void aDocumentThatCannotBeEditedHasNoButtons() throws Exception {
        Node node = shown(block7(DELETED), new Context(null), 840, "a-step-that-is-not-there-read-only");
        assertEquals(1, told(node).size());
        assertEquals(List.of(), buttons(node));
    }

    @Test
    void aPlaceForNothingIsRemovedFromTheDrawing() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(text("/review.txt") + "  ghost at 1,1\n"), editable(saved), 840, "a-place-for-nothing");
        assertEquals(List.of("The drawing has a place for a step that is not there: ghost."), told(node));
        onFx(() -> {
            button(node, "Remove it from the drawing").fire();
            return null;
        });
        assertEquals(text("/review.txt"), saved(saved) + "\n");
    }

    /** The trial process after a person wrote a step between the first two, in the process part alone. */
    private static final String NEW_STEP = text("/review.txt").replace("      then check @id=draft-check when \"Hand in\"\n", """
                  then spell
                task spell: Check the spelling
                  then check when "Hand in"
            """);

    @Test
    void aNewStepIsToldOnceAndPlacedWithItsArrows() throws Exception {
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(NEW_STEP), editable(saved), 840, "a-new-step");
        assertEquals(List.of("\u201cCheck the spelling\u201d is not in the drawing."), told(node));
        assertEquals(List.of("Place it in the drawing"), buttons(node));
        onFx(() -> {
            button(node, "Place it in the drawing").fire();
            return null;
        });
        BpmnText.Parsed after = BpmnText.read(saved(saved));
        assertTrue(after.sound(), after.problems().toString());
        assertEquals(BpmnText.read(NEW_STEP).diagram().process(), after.diagram().process(), "only the drawing changes");
        Node placed = shown(block7(saved(saved)), editable(new ArrayList<>()), 840, "a-new-step-placed");
        assertTrue(String.join(" ", texts(placed).stream().map(Text::getText).toList()).contains("spelling"));
    }

    @Test
    void anEndGoesToTheRightOfANewStepBeforeIt() throws Exception {
        String text = text("/review.txt").replace("      then stopped @id=again-stopped otherwise\n", "      then tell @id=again-tell otherwise\n")
                .replace("    end stopped: Stopped without acceptance\n", """
                    task tell: Tell the author
                      then stopped
                    end stopped: Stopped without acceptance
                """);
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(text), editable(saved), 840, "a-new-step-before-an-end");
        assertEquals(List.of("\u201cTell the author\u201d is not in the drawing."), told(node));
        assertEquals(List.of("Place it in the drawing"), buttons(node));
        onFx(() -> {
            button(node, "Place it in the drawing").fire();
            return null;
        });
        BpmnText.Parsed after = BpmnText.read(saved(saved));
        assertEquals(List.of(), after.problems());
        BpmnBounds end = after.diagram().layout().shapes().get("stopped").bounds();
        BpmnBounds step = after.diagram().layout().shapes().get("tell").bounds();
        assertTrue(end.x() > step.x() + step.width(), "the end is to the right: " + end + " and " + step);
        assertEquals(BpmnText.read(text).diagram().layout().shapes().get("stopped").bounds().y(), end.y(), "at the height it had");
        shown(block7(saved(saved)), editable(new ArrayList<>()), 840, "a-new-step-before-an-end-placed");
    }

    @Test
    void severalNewStepsAreOneMessageAndAnArrowElsewhereAnother() throws Exception {
        String text = NEW_STEP.replace("    end accepted: Accepted\n", "    end accepted: Accepted\n    task file: File the draft\n")
                .replace("  again then stopped: 560,110 660,110\n", "");
        List<String> saved = new ArrayList<>();
        Node node = shown(block7(text), editable(saved), 840, "two-new-steps");
        assertEquals(List.of("\u201cCheck the spelling\u201d and \u201cFile the draft\u201d are not in the drawing.",
                "The arrow from \u201cIs a round left?\u201d to \u201cStopped without acceptance\u201d is not in the drawing."), told(node));
        assertEquals(List.of("Place them in the drawing", "Draw the arrow"), buttons(node));
        onFx(() -> {
            button(node, "Place them in the drawing").fire();
            return null;
        });
        assertEquals(1, BpmnText.read(saved(saved)).problems().size(), "the other arrow has a button of its own");
        List<String> again = new ArrayList<>();
        Node left = shown(block7(saved(saved)), editable(again), 840, "two-new-steps-placed");
        onFx(() -> {
            button(left, "Draw the arrow").fire();
            return null;
        });
        assertTrue(BpmnText.read(saved(again)).sound());
        shown(block7(saved(again)), editable(new ArrayList<>()), 840, "two-new-steps-and-the-arrow");
    }

    @Test
    void whereNothingCanBeEditedOrPlacedTheLineIsTold() throws Exception {
        Node closed = shown(block7(NEW_STEP), new Context(null), 840, "a-new-step-read-only");
        assertEquals(List.of(), buttons(closed));
        assertEquals(4, told(closed).size());
        String poolNotPlaced = NEW_STEP.replaceFirst("(?m)^  review at .*\\n", "");
        Node node = shown(block7(poolNotPlaced), editable(new ArrayList<>()), 840, "no-place-for-the-pool");
        assertEquals(List.of("Remove it from the drawing"), buttons(node), "the pool has no place itself; the old arrow has its button");
        assertTrue(told(node).getFirst().startsWith("Line "), told(node).getFirst());
    }

    @Test
    void namesTheProcessAndTheTopicsOfItsRequests() {
        assertEquals(List.of("Review of a draft", "Draft writing", "Draft review"),
                kind.named(block("/review.txt")).stream().map(Named::label).toList());
    }
}
