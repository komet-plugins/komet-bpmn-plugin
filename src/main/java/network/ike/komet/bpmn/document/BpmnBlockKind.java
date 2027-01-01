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

import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.coordinate.edit.EditCoordinate;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import network.ike.docs.bpmn.BpmnConcept;
import network.ike.docs.bpmn.BpmnDiagram;
import network.ike.docs.bpmn.BpmnFigures;
import network.ike.docs.bpmn.BpmnPool;
import network.ike.docs.bpmn.BpmnStep;
import network.ike.docs.bpmn.BpmnStepKind;
import network.ike.docs.bpmn.BpmnText;
import network.ike.docs.figure.Figure;
import network.ike.komet.document.BlockKnowledge;
import network.ike.komet.document.DecisionFigure;
import network.ike.komet.document.StructuredBlockKind;
import network.ike.komet.document.StructuredBlocks;
import network.ike.komet.document.print.FittedFigureNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The {@code [bpmn]} block of an IKE Document: a process drawn from the positions in its text, by
 * the same code that draws it in the documentation build, so the Reading view, the page and the
 * print show one picture. The block is edited as its text.
 *
 * <p>A text with something wrong is drawn as far as it can be read, with what is wrong and what a
 * person can do about it under it ({@link ProcessMistakes}).
 * On a page such a block prints as its source.
 *
 * <p>Saving the block writes its process to the knowledge base ({@link StoredProcess}). Where the
 * knowledge base has the process as the text states it, the drawing is made from the stored
 * trees; where it has another, or none, a line under the drawing says so.
 *
 * <p>A link to another process is drawn as plain words, since the surface has no way yet to go to
 * another document's block.
 */
public final class BpmnBlockKind implements StructuredBlockKind {

    /** The block style, as the documents write it. */
    public static final String STYLE = "bpmn";

    /** The face that the figures' text is measured for. */
    private static final String FACE = "Helvetica";

    /** Creates the kind, which Komet finds as a service. */
    public BpmnBlockKind() {
    }

    @Override
    public String style() {
        return STYLE;
    }

    @Override
    public String name() {
        return "process";
    }

    @Override
    public boolean states(Source source) {
        return BpmnText.read(source.content()).sound();
    }

    @Override
    public Node view(Source source, Context context) {
        BpmnText.Parsed parsed = BpmnText.read(source.content());
        Standing standing = standing(parsed, context);
        VBox box = new VBox(6);
        box.getStyleClass().add("stamped-document-process");
        box.setFillWidth(true);
        if (parsed.diagram() != null) {
            box.getChildren().add(new FittedFigureNode(DecisionFigure.of(figure(standing.drawn())), FACE));
        }
        if (!parsed.sound()) {
            Optional<BpmnDiagram> stored = parsed.diagram() == null || context == null || context.view() == null
                    ? Optional.empty() : StoredProcess.read(parsed.diagram(), context.view());
            box.getChildren().add(new ProcessMistakes(source, parsed, stored, context).node());
        }
        if (!standing.words().isEmpty()) {
            standing.words().lines().forEach(line -> box.getChildren().add(ProcessMistakes.plainText(line)));
        }
        return box;
    }

    /**
     * How a block's text stands to the knowledge base.
     *
     * @param drawn what is drawn: the stored process when the text states the same, else the text's
     * @param words what a person is told of it; empty when nothing is to be said
     */
    record Standing(BpmnDiagram drawn, String words) {
    }

    static Standing standing(BpmnText.Parsed parsed, Context context) {
        if (!parsed.sound()) {
            return new Standing(parsed.diagram(), "");
        }
        String oneWay = oneWay(parsed.diagram());
        if (context == null || context.view() == null) {
            return new Standing(parsed.diagram(), oneWay.strip());
        }
        Optional<BpmnDiagram> stored = StoredProcess.read(parsed.diagram(), context.view());
        if (stored.isPresent() && stored.get().equals(parsed.diagram())) {
            return new Standing(stored.get(), "Drawn from the knowledge base." + oneWay);
        }
        // a save that waits for a concept is told nowhere else: the reason is the text's own
        String waits = lacks(StoredProcess.missing(parsed.diagram(), context.view()));
        return new Standing(parsed.diagram(), (stored.isEmpty() ? "This process is not in the knowledge base."
                : "Differs from the version in the knowledge base.") + waits + oneWay);
    }

    /**
     * The decisions that only one arrow leaves, and that arrow has a condition: the process does
     * not say what happens when the condition does not hold. That is no mistake in the text, so the
     * process is written all the same. Each has a line of its own.
     */
    private static String oneWay(BpmnDiagram diagram) {
        StringBuilder lines = new StringBuilder();
        for (BpmnPool pool : diagram.process().pools()) {
            for (BpmnStep step : pool.allSteps()) {
                if (step.kind() == BpmnStepKind.EXCLUSIVE && step.then().size() == 1 && !step.then().getFirst().otherwise()
                        && !step.then().getFirst().label().isBlank()) {
                    lines.append("\nThe only arrow from ").append(diagram.called(step.id()))
                            .append(" has a condition. The process does not say what happens when it does not hold.");
                }
            }
        }
        return lines.toString();
    }

    /** What the knowledge base lacks of the concepts a process names, as a line of its own. */
    private static String lacks(List<String> missing) {
        return missing.isEmpty() ? "" : "\nIt has no concept \u201c" + missing.getFirst() + "\u201d"
                + (missing.size() == 1 ? "." : " and lacks " + (missing.size() - 1) + " more.");
    }

    private static Figure figure(BpmnDiagram diagram) {
        return BpmnFigures.figure(diagram, anchor -> false);
    }

    @Override
    public Optional<Editor> editor(Source source, Context context) {
        return Optional.empty();
    }

    @Override
    public List<DecisionFigure> figures(Source source, Context context) {
        BpmnText.Parsed parsed = BpmnText.read(source.content());
        return parsed.sound() ? List.of(DecisionFigure.of(figure(parsed.diagram()))) : List.of();
    }

    /** The concepts the process names: the process itself, and what its pools and steps are, stand for and ask. */
    @Override
    public List<Named> named(Source source) {
        BpmnText.Parsed parsed = BpmnText.read(source.content());
        if (parsed.diagram() == null) {
            return List.of();
        }
        List<Named> named = new ArrayList<>();
        name(named, parsed.diagram().process().concept());
        for (BpmnPool pool : parsed.diagram().process().pools()) {
            name(named, pool.link());
            name(named, pool.concept());
            for (BpmnStep step : pool.allSteps()) {
                name(named, step.link());
                name(named, step.concept());
                name(named, step.request());
            }
        }
        return List.copyOf(named);
    }

    private static void name(List<Named> named, BpmnConcept concept) {
        if (concept != null && !concept.label().isEmpty()) {
            named.add(new Named(Naming.CONCEPT, concept.identifier() == null ? concept.key() : concept.identifier(),
                    concept.label(), Optional.empty(), ""));
        }
    }

    @Override
    public Optional<Written> write(Source source, long block, Optional<String> previous, ViewCalculator view, EditCoordinate edit) {
        return Optional.of(StoredProcess.write(source.content(), view, edit,
                StructuredBlocks.context(block, previous.map(text -> Source.of(text).content())), StructuredBlocks.moduleOf(block, view),
                new StoredProcess.Earlier() {
                    @Override
                    public boolean wrote(PublicId component) {
                        return BlockKnowledge.wrote(block, component);
                    }

                    @Override
                    public Stream<String> texts() {
                        return StructuredBlocks.committedTexts(block).map(text -> Source.of(text).content());
                    }
                }));
    }
}
