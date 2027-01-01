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

package network.ike.komet.bpmn;

import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.transaction.StampedWriter;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.State;
import network.ike.docs.bpmn.BpmnConcept;
import network.ike.docs.bpmn.BpmnDiagram;
import network.ike.docs.bpmn.BpmnStepKind;
import network.ike.docs.bpmn.BpmnText;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A process between its text, its tree and a real store: every kind of step of the first set, the
 * drawing, the identity that a rewritten process keeps, and what the two checks say.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BpmnExpressionIT {

    private static final PublicId ABOUT = id("concept/book-loan");
    private static final PublicId WRITING = id("concept/draft-writing");
    private static final PublicId REVIEW = id("concept/draft-review");

    private final Map<Long, BpmnConcept> tokens = new HashMap<>();
    private long time = 1_970_000_000_000L;

    /** Finds a concept of the text by the key of its token, and names it again by the same token. */
    private final BpmnBlocks.Concepts concepts = new BpmnBlocks.Concepts() {
        @Override
        public OptionalLong nid(BpmnConcept token) {
            PublicId concept = id("key/" + token.key());
            if (!PrimitiveData.get().hasPublicId(concept)) {
                return OptionalLong.empty();
            }
            long nid = EntityService.get().nidForConcept(concept);
            tokens.put(nid, token);
            return OptionalLong.of(nid);
        }

        @Override
        public BpmnConcept token(long conceptNid) {
            return tokens.get(conceptNid);
        }
    };

    private static PublicId id(String name) {
        return PublicIds.of(UUID.nameUUIDFromBytes(("bpmn-expression-it/" + name).getBytes(StandardCharsets.UTF_8)));
    }

    private static long nid(PublicId concept) {
        return EntityService.get().nidForConcept(concept);
    }

    @BeforeAll
    void startStore() {
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        StampedWriter terms = writer();
        for (ProcessConcept concept : ProcessConcept.values()) {
            terms.concept(concept.publicId());
        }
        for (PublicId concept : List.of(ABOUT, WRITING, REVIEW, id("key/LateFee"), id("key/Shelving"), id("key/Catalogue"),
                id("key/DraftWriting"), id("key/DraftReview"))) {
            terms.concept(concept);
        }
        terms.pattern(ProcessPattern.PROCESS_DEFINITION_PATTERN.publicId(), ProcessConcept.PROCESS_DEFINITION, ProcessConcept.PROCESS_STRUCTURE,
                StampedWriter.field(ProcessConcept.PROCESS_CONTENT, ProcessConcept.PROCESS_STRUCTURE, KernelConcept.DITREE_FIELD));
        terms.pattern(ProcessPattern.DIAGRAM_LAYOUT_PATTERN.publicId(), ProcessConcept.DIAGRAM_LAYOUT, ProcessConcept.LAYOUT_STRUCTURE,
                StampedWriter.field(ProcessConcept.LAYOUT_CONTENT, ProcessConcept.LAYOUT_STRUCTURE, KernelConcept.DITREE_FIELD));
        terms.commit();
    }

    @AfterAll
    void stopStore() {
        PrimitiveData.stop();
    }

    private StampedWriter writer() {
        return StampedWriter.open("version " + time, State.ACTIVE, time++,
                KernelConcept.USER, KernelConcept.PRIMORDIAL_MODULE, KernelConcept.PRIMORDIAL_PATH);
    }

    /** Writes each tree as the next version of one new semantic, and gives back what is stored. */
    private List<DiTreeEntity> write(ProcessPattern pattern, DiTreeEntity... versions) {
        PublicId semantic = PublicIds.newRandom();
        for (DiTreeEntity version : versions) {
            StampedWriter writer = writer();
            writer.semantic(semantic, pattern.publicId(), ABOUT, version);
            writer.commit();
        }
        SemanticEntity<SemanticEntityVersion> stored =
                EntityHandle.get(EntityService.get().nidForSemantic(pattern.publicId(), semantic)).expectSemantic();
        return stored.versions().stream().sorted(Comparator.comparingLong(version -> version.stamp().time()))
                .map(version -> (DiTreeEntity) version.fieldValues().get(0)).toList();
    }

    private static BpmnDiagram diagram(String text) {
        BpmnText.Parsed parsed = BpmnText.read(text);
        assertTrue(parsed.sound(), () -> "the text is sound: " + parsed.problems());
        return parsed.diagram();
    }

    private static String firstSet() {
        return resource("/first-set.txt");
    }

    private static String resource(String name) {
        try (InputStream in = BpmnExpressionIT.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The trial process of the plan of 2026-12-30, with every kind of node that a kernel directs. */
    private static BpmnBuilder review() {
        BpmnBuilder builder = BpmnBuilder.process("trial-review").named("Review of a draft");
        fillReview(builder, nid(WRITING), nid(REVIEW));
        return builder;
    }

    private static void fillReview(BpmnBuilder builder, long writing, long review) {
        BpmnBuilder.Part pool = builder.participant("review", "Review").main();
        pool.step(BpmnStepKind.START, "begins", "Review begins").then("begins-draft", "draft");
        pool.step(BpmnStepKind.USER_TASK, "draft", "Author writes the draft").request(writing)
                .then("draft-check", "check").named("Hand in");
        BpmnBuilder.Part check = pool.step(BpmnStepKind.USER_TASK, "check", "Reviewer decides").request(review);
        check.then("check-accepted", "accepted").named("Accept").ifChosen();
        check.then("check-again", "again").named("Send back").otherwise();
        BpmnBuilder.Part again = pool.step(BpmnStepKind.EXCLUSIVE, "again", "Is a round left?");
        again.then("again-draft", "draft").named("fewer than three drafts").ifDoneFewerThan("draft", 3);
        again.then("again-stopped", "stopped").otherwise();
        pool.step(BpmnStepKind.END, "accepted", "Accepted");
        pool.step(BpmnStepKind.END, "stopped", "Stopped without acceptance");
    }

    private static Map<String, UUID> uuids(DiTreeEntity tree) {
        Map<String, UUID> uuids = new HashMap<>();
        BpmnExpression process = new BpmnExpression(tree);
        process.nodes().forEach(element -> {
            String name = element instanceof BpmnElement.Condition
                    ? process.parent(element.vertexIndex()).orElseThrow().identifier() + " condition" : element.identifier();
            uuids.put(name, process.vertex(element.vertexIndex()).asUuidArray()[0]);
        });
        return uuids;
    }

    private static List<String> findings(BpmnExpression process) {
        return process.checkDirects().collect(finding -> finding.message()).castToList();
    }

    @Test
    void theFirstSetComesBackFromTheStoreAsItWasWritten() {
        BpmnDiagram diagram = diagram(firstSet());
        DiTreeEntity process = write(ProcessPattern.PROCESS_DEFINITION_PATTERN, BpmnBlocks.tree(diagram.process(), concepts)).getFirst();
        DiTreeEntity layout = write(ProcessPattern.DIAGRAM_LAYOUT_PATTERN, BpmnBlocks.layoutTree(diagram.process(), diagram.layout())).getFirst();

        BpmnExpression read = process.adapt(BpmnExpression.factory());
        assertEquals(List.of(), read.check().castToList());
        assertEquals(diagram.process(), BpmnBlocks.process(read, diagram.process().concept(), concepts));
        assertEquals(diagram.layout(), BpmnBlocks.layout(diagram.process(), layout));
        assertEquals(BpmnText.write(diagram), BpmnText.write(new BpmnDiagram(
                BpmnBlocks.process(read, diagram.process().concept(), concepts), BpmnBlocks.layout(diagram.process(), layout))),
                "the text is the same, letter for letter");
    }

    @Test
    void aTextThatIsReadAgainIsTheSameTree() {
        BpmnDiagram diagram = diagram(firstSet());
        List<DiTreeEntity> process = write(ProcessPattern.PROCESS_DEFINITION_PATTERN,
                BpmnBlocks.tree(diagram.process(), concepts), BpmnBlocks.tree(diagram.process(), concepts));
        assertEquals(process.get(0), process.get(1), "a writer can see that there is nothing to write");
        assertEquals(uuids(process.get(0)), uuids(process.get(1)));
        List<DiTreeEntity> layout = write(ProcessPattern.DIAGRAM_LAYOUT_PATTERN,
                BpmnBlocks.layoutTree(diagram.process(), diagram.layout()), BpmnBlocks.layoutTree(diagram.process(), diagram.layout()));
        assertEquals(layout.get(0), layout.get(1), "a writer can see that there is nothing to write");
    }

    @Test
    void aStepThatIsRenamedAndMadeAnotherKindOfTaskIsTheSameStep() {
        String text = firstSet();
        List<DiTreeEntity> stored = write(ProcessPattern.PROCESS_DEFINITION_PATTERN,
                BpmnBlocks.tree(diagram(text).process(), concepts),
                BpmnBlocks.tree(diagram(text.replace("send task refuse: Tell the reader", "user task refuse: Call the reader")).process(), concepts));
        assertEquals(uuids(stored.get(0)), uuids(stored.get(1)));
        assertNotEquals(stored.get(0), stored.get(1));
        BpmnElement.Step step = new BpmnExpression(stored.get(1)).step("refuse").orElseThrow();
        assertEquals(BpmnStepKind.USER_TASK, step.kind().orElseThrow());
        assertEquals("Call the reader", step.name());
    }

    @Test
    void whatAReaderAsksOfAStep() {
        BpmnExpression process = new BpmnExpression(BpmnBlocks.tree(diagram(firstSet()).process(), concepts));
        BpmnElement.Step valid = process.step("valid").orElseThrow();
        assertEquals(List.of("fork", "refuse"), valid.outgoing().collect(BpmnElement.SequenceFlow::targetIdentifier).castToList());
        assertEquals(List.of("check"), valid.incoming().collect(flow -> flow.source().orElseThrow().identifier()).castToList());
        assertEquals("desk", valid.lane().orElseThrow().identifier());
        assertEquals("library", valid.participant().orElseThrow().identifier());
        assertEquals(List.of("library", "reader", "catalogue", "supplier"),
                process.participants().collect(BpmnElement.Participant::identifier).castToList());
        assertTrue(process.participants().getFirst().main());
    }

    @Test
    void theTrialProcessDirects() {
        BpmnExpression process = new BpmnExpression(write(ProcessPattern.PROCESS_DEFINITION_PATTERN, review().build()).getFirst());
        assertEquals(List.of(), findings(process));
        BpmnElement.Step check = process.step("check").orElseThrow();
        assertEquals(nid(REVIEW), check.requestTopic().orElseThrow());
        assertEquals(List.of("Accept", "Send back"), check.outgoing().collect(BpmnElement::name).castToList());
        assertEquals(BpmnElement.ConditionKind.CHOSEN, check.outgoing().getFirst().condition().orElseThrow().kind().orElseThrow());
        BpmnElement.Condition round = process.step("again").orElseThrow().outgoing().getFirst().condition().orElseThrow();
        assertEquals("draft", round.countedElement());
        assertEquals(3, round.countLimit().orElseThrow());
    }

    @Test
    void aConditionKeepsItsIdentityWhenItsKindChanges() {
        BpmnBuilder other = BpmnBuilder.process("p");
        BpmnBuilder.Part pool = other.participant("pool", "");
        pool.step(BpmnStepKind.USER_TASK, "a", "").then("way", "a").ifChosen();
        BpmnBuilder counted = BpmnBuilder.process("p");
        counted.participant("pool", "").step(BpmnStepKind.USER_TASK, "a", "").then("way", "a").ifDoneFewerThan("a", 2);
        List<DiTreeEntity> stored = write(ProcessPattern.PROCESS_DEFINITION_PATTERN, other.build(), counted.build());
        assertEquals(uuids(stored.get(0)), uuids(stored.get(1)));
        assertTrue(uuids(stored.get(0)).containsKey("way condition"));
    }

    @Test
    void theTrialProcessComesBackFromTheStoreAsItWasWritten() {
        BpmnDiagram diagram = diagram(resource("/review.txt"));
        DiTreeEntity stored = write(ProcessPattern.PROCESS_DEFINITION_PATTERN, BpmnBlocks.tree(diagram.process(), concepts)).getFirst();
        BpmnExpression read = new BpmnExpression(stored);
        assertEquals(List.of(), findings(read), "a kernel can direct from it");
        assertEquals(nid(id("key/DraftReview")), read.step("check").orElseThrow().requestTopic().orElseThrow());
        BpmnDiagram again = new BpmnDiagram(BpmnBlocks.process(read, diagram.process().concept(), concepts), diagram.layout());
        assertEquals(diagram, again);
        assertEquals(resource("/review.txt"), BpmnText.write(again), "the text is the same, letter for letter");
    }

    @Test
    void theTreeOfTheTextIsTheTreeOfTheBuilder() {
        DiTreeEntity text = BpmnBlocks.tree(diagram(resource("/review.txt")).process(), concepts);
        BpmnBuilder builder = BpmnBuilder.process("trial-review").named("Review of a draft");
        fillReview(builder, nid(id("key/DraftWriting")), nid(id("key/DraftReview")));
        List<DiTreeEntity> stored = write(ProcessPattern.PROCESS_DEFINITION_PATTERN, text, builder.build());
        assertEquals(stored.get(0), stored.get(1));
    }

    @Test
    void aConceptThatIsNotFoundIsNamed() {
        BpmnDiagram diagram = diagram("process: k:P[] @id=p\n  pool a: A\n    task b: B\n      concept = k:Unknown[Not here]\nlayout:\n  a at 0,0 size 400x200\n  b at 40,40\n");
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> BpmnBlocks.tree(diagram.process(), concepts));
        assertTrue(refused.getMessage().contains("k:Unknown[Not here]"), refused.getMessage());
    }

    @Test
    void theCheckNamesWhatIsNoProcess() {
        BpmnBuilder builder = BpmnBuilder.process("p");
        BpmnBuilder.Part pool = builder.participant("a", "A");
        BpmnBuilder.Part other = builder.participant("b", "B");
        pool.step(BpmnStepKind.TASK, "one", "").then("one-gone", "gone");
        pool.step(BpmnStepKind.TASK, "one", "").then("one-far", "far");
        pool.step(BpmnStepKind.EXCLUSIVE, "gate", "").then("gate-one", "one").ifChosen();
        pool.step(BpmnStepKind.TASK, "count", "").then("count-one", "one").ifDoneFewerThan("nothing", 0);
        pool.step(BpmnStepKind.RULE_TASK, "asks", "").request(nid(WRITING));
        pool.sends("a-one", "one");
        other.step(BpmnStepKind.TASK, "far", "");
        List<String> messages = builder.expression().check().collect(finding -> finding.message()).castToList();
        for (String expected : List.of(
                "The way \"one-gone\" reaches \"gone\", which is no step of the process",
                "The step \"one\" has the identifier of another element",
                "The way \"one-far\" reaches a step of another pool",
                "The condition of the way \"gate-one\" asks what a person chose, and no person does the step",
                "The condition of the way \"count-one\" counts \"nothing\", which is no step of the process",
                "The condition of the way \"count-one\" has no limit of one or more",
                "The step \"asks\" asks a request, and no person does it",
                "The message \"a-one\" reaches its own pool")) {
            assertTrue(messages.contains(expected), expected + "\nis not among\n" + String.join("\n", messages));
        }
        assertEquals(8, messages.size(), String.join("\n", messages));
    }

    @Test
    void theCheckBeforeALaunchNamesWhatAKernelCannotDirect() {
        BpmnBuilder builder = BpmnBuilder.process("p");
        BpmnBuilder.Part pool = builder.participant("a", "A");
        pool.step(BpmnStepKind.USER_TASK, "ask", "").then("ask-one", "one").named("Go on");
        BpmnBuilder.Part one = pool.step(BpmnStepKind.EXCLUSIVE, "one", "");
        one.then("one-two", "two").named("words only");
        one.then("one-end", "end").ifDoneFewerThan("ask", 2);
        pool.step(BpmnStepKind.EXCLUSIVE, "two", "").then("two-one", "one");
        pool.step(BpmnStepKind.PARALLEL, "split", "");
        pool.step(BpmnStepKind.END, "end", "");
        BpmnExpression process = builder.expression();
        assertEquals(List.of(), process.check().castToList(), "people can read it");
        assertEquals(List.of(
                "the process has 0 starts, and a kernel begins at one",
                "The step \"ask\" does not say the topic of its request",
                "The way \"one-two\" has no condition that a kernel can decide, and is not the default way",
                "The step \"one\" has no default way",
                "The step \"split\" is a parallel gateway, which a kernel does not direct yet",
                "The step \"split\" has no way out and is no end",
                "The step \"one\" is in a loop that passes only through gateways",
                "The step \"two\" is in a loop that passes only through gateways"), findings(process));
    }

    @Test
    void theVerticesAreNumberedInTheOrderOfTheText() {
        for (DiTreeEntity tree : List.of(review().build(), BpmnBlocks.tree(diagram(firstSet()).process(), concepts))) {
            int[] next = {0};
            inOrder(tree, tree.root().vertexIndex(), next);
            assertEquals(tree.vertexCount(), next[0]);
        }
        assertFalse(review().expression().steps().isEmpty());
    }

    private static void inOrder(DiTreeEntity tree, int vertex, int[] next) {
        assertEquals(next[0]++, vertex);
        tree.successors(vertex).forEach(child -> inOrder(tree, child, next));
    }
}
