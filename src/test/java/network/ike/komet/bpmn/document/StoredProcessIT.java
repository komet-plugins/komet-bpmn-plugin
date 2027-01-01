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
import dev.ikm.tinkar.common.id.PublicIds;
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.coordinate.Calculators;
import dev.ikm.tinkar.coordinate.edit.EditCoordinateRecord;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.EntityHandle;
import dev.ikm.tinkar.entity.SemanticEntity;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.EntityVertex;
import dev.ikm.tinkar.entity.transaction.StampedWriter;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.State;
import network.ike.docs.bpmn.BpmnDiagram;
import network.ike.docs.bpmn.BpmnFault;
import network.ike.docs.bpmn.BpmnFixes;
import network.ike.docs.bpmn.BpmnText;
import network.ike.komet.bpmn.BpmnExpression;
import network.ike.komet.bpmn.ProcessConcept;
import network.ike.komet.bpmn.ProcessPattern;
import network.ike.komet.document.LocalConcepts;
import network.ike.komet.document.StructuredBlockKind.Context;
import network.ike.komet.document.StructuredBlockKind.Written;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Saving a process block, in a real store: the first save writes the process and its drawing, a
 * save that changes nothing writes nothing, and an edit writes a version of what it changed. The
 * tests are the edits of one block, in order.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class StoredProcessIT {

    private static final String REVIEW = "7f6f1f0a-3a2c-4a53-9a39-0d5f4f1f7a01";
    private static final String WRITING = "7f6f1f0a-3a2c-4a53-9a39-0d5f4f1f7a02";
    private static final String CHECKING = "7f6f1f0a-3a2c-4a53-9a39-0d5f4f1f7a03";

    /** The trial process, whose concepts are named by their public ids. */
    private static final String TEXT = resource("/review.txt").replace("k:TrialReview[", "k:uuid=" + REVIEW + "[")
            .replace("k:DraftWriting[", "k:uuid=" + WRITING + "[").replace("k:DraftReview[", "k:uuid=" + CHECKING + "[");
    private static final String RENAMED = TEXT.replace(": Reviewer decides", ": The reviewer decides");
    private static final String MOVED = RENAMED.replace("accepted at 357,210", "accepted at 357,214");

    private EditCoordinateRecord edit;
    private ViewCalculator view;

    private static String resource(String name) {
        try (InputStream in = StoredProcessIT.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PublicId id(String uuid) {
        return PublicIds.of(UUID.fromString(uuid));
    }

    @BeforeAll
    void startStore() {
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        StampedWriter terms = StampedWriter.open("The names", State.ACTIVE, 1_000_000L, KernelConcept.USER,
                KernelConcept.PRIMORDIAL_MODULE, KernelConcept.DEVELOPMENT_PATH);
        for (ProcessConcept concept : ProcessConcept.values()) {
            terms.concept(concept.publicId());
        }
        for (String concept : new String[] {REVIEW, WRITING, CHECKING}) {
            terms.concept(id(concept));
        }
        terms.pattern(ProcessPattern.PROCESS_DEFINITION_PATTERN.publicId(), ProcessConcept.PROCESS_DEFINITION, ProcessConcept.PROCESS_STRUCTURE,
                StampedWriter.field(ProcessConcept.PROCESS_CONTENT, ProcessConcept.PROCESS_STRUCTURE, KernelConcept.DITREE_FIELD));
        terms.pattern(ProcessPattern.DIAGRAM_LAYOUT_PATTERN.publicId(), ProcessConcept.DIAGRAM_LAYOUT, ProcessConcept.LAYOUT_STRUCTURE,
                StampedWriter.field(ProcessConcept.LAYOUT_CONTENT, ProcessConcept.LAYOUT_STRUCTURE, KernelConcept.DITREE_FIELD));
        terms.commit();
        edit = EditCoordinateRecord.make(KernelConcept.USER.nid(), KernelConcept.PRIMORDIAL_MODULE.nid(), KernelConcept.DEVELOPMENT_PATH.nid());
        view = Calculators.View.Default();
    }

    @AfterAll
    void stopStore() {
        PrimitiveData.stop();
    }

    private String save(String text, String before) {
        return save(text, before, StoredProcess.Earlier.NONE);
    }

    /** A block that wrote the pending version or not, and whose document had these texts at its commits. */
    private static StoredProcess.Earlier earlier(boolean wrote, String... texts) {
        return new StoredProcess.Earlier() {
            @Override
            public boolean wrote(PublicId component) {
                return wrote;
            }

            @Override
            public Stream<String> texts() {
                return Stream.of(texts);
            }
        };
    }

    private String save(String text, String before, StoredProcess.Earlier earlier) {
        Written written = StoredProcess.write(text, view, edit,
                new LocalConcepts.Context(false, LocalConcepts.Names.NONE, Optional.ofNullable(before)), OptionalLong.empty(), earlier);
        assertFalse(written.blocked(), written.message());
        return written.message();
    }

    private void commit() {
        for (PublicId id : new PublicId[] {StoredProcess.definitionId(id(REVIEW)), StoredProcess.layoutId(id(REVIEW))}) {
            SemanticEntityVersion head = view.latest(PrimitiveData.nid(id)).isPresent()
                    ? (SemanticEntityVersion) view.latest(PrimitiveData.nid(id)).get() : null;
            if (head != null && head.uncommitted()) {
                dev.ikm.tinkar.entity.transaction.Transaction.forVersion(head).orElseThrow().commit();
            }
        }
    }

    private static int versions(PublicId id) {
        SemanticEntity<SemanticEntityVersion> semantic = EntityHandle.get(PrimitiveData.nid(id)).expectSemantic();
        return semantic.versions().size();
    }

    private int processVersions() {
        return versions(StoredProcess.definitionId(id(REVIEW)));
    }

    private int drawingVersions() {
        return versions(StoredProcess.layoutId(id(REVIEW)));
    }

    private UUID step(String step) {
        DiTreeEntity tree = (DiTreeEntity) ((SemanticEntityVersion) view.latest(
                PrimitiveData.nid(StoredProcess.definitionId(id(REVIEW)))).get()).fieldValues().get(0);
        BpmnExpression read = new BpmnExpression(tree);
        EntityVertex vertex = read.vertex(read.step(step).orElseThrow().vertexIndex());
        return vertex.asUuid();
    }

    private String standing(String text) {
        return BpmnBlockKind.standing(BpmnText.read(text), new Context(view)).words();
    }

    private UUID checkBefore;

    @Test
    @Order(1)
    void aBlockWhoseConceptIsMissingWaitsForIt() {
        String unknown = TEXT.replace(CHECKING, "7f6f1f0a-3a2c-4a53-9a39-0d5f4f1f7aff");
        assertEquals("The process was not written: the knowledge base has no concept \u201cDraft review\u201d. "
                + "The text of the process is saved.", save(unknown, null));
        assertEquals("This process is not in the knowledge base.", standing(TEXT));
        assertEquals("This process is not in the knowledge base.\nIt has no concept \u201cDraft review\u201d.", standing(unknown));
        assertEquals("This process is not in the knowledge base.\nIt has no concept \u201cBook loan\u201d and lacks 1 more.", standing("""
                process: k:BookLoan[Book loan] @id=loan
                  main pool library: Library
                    subprocess shelve: Shelve the book
                      process = k:Shelving[] @id=shelving
                layout:
                  library at 0,0 size 400x120
                  shelve at 100,20
                """));
    }

    @Test
    @Order(2)
    void theFirstSaveWritesTheProcessAndItsDrawing() {
        assertEquals("Wrote the process Review of a draft as its first version; uncommitted, commit to keep it.", save(TEXT, null));
        assertEquals(1, processVersions());
        assertEquals(1, drawingVersions());
        assertEquals("Drawn from the knowledge base.", standing(TEXT));
        checkBefore = step("check");
        commit();
        assertEquals("Drawn from the knowledge base.", standing(TEXT));
    }

    @Test
    @Order(3)
    void aSaveThatChangesNothingWritesNothing() {
        assertTrue(save(TEXT, TEXT).endsWith("nothing was written."));
        assertEquals(1, processVersions());
        assertEquals(1, drawingVersions());
    }

    @Test
    @Order(4)
    void aRenamedStepIsAVersionOfTheProcessAloneAndTheSameStep() {
        assertEquals("Differs from the version in the knowledge base.", standing(RENAMED));
        assertEquals("Wrote a new version of the process Review of a draft; uncommitted, commit to keep it.", save(RENAMED, TEXT));
        assertEquals(2, processVersions());
        assertEquals(1, drawingVersions());
        assertEquals(checkBefore, step("check"));
        assertEquals("Drawn from the knowledge base.", standing(RENAMED));
        assertEquals("Differs from the version in the knowledge base.\nIt has no concept \u201cDraft review\u201d.",
                standing(TEXT.replace(CHECKING, "7f6f1f0a-3a2c-4a53-9a39-0d5f4f1f7aff")));
        commit();
    }

    @Test
    @Order(5)
    void aMovedStepIsAVersionOfTheDrawingAlone() {
        assertEquals("Wrote a new version of the drawing of Review of a draft; uncommitted, commit to keep it.", save(MOVED, RENAMED));
        assertEquals(2, processVersions());
        assertEquals(2, drawingVersions());
    }

    @Test
    @Order(6)
    void aSecondEditBeforeTheCommitRewritesThePendingVersion() {
        String again = MOVED.replace("accepted at 357,214", "accepted at 357,218");
        assertEquals("Rewrote the drawing of Review of a draft in the uncommitted version; uncommitted, commit to keep it.", save(again, MOVED));
        assertEquals(2, drawingVersions());
        commit();
    }

    @Test
    @Order(7)
    void aBlockThatDidNotStateTheStoredProcessDoesNotReplaceIt() {
        String other = TEXT.replace(": Reviewer decides", ": Someone else decides");
        assertTrue(save(other, null).contains("already has a different process in the knowledge base"));
        assertEquals(2, processVersions());
        assertEquals(2, drawingVersions());
    }

    @Test
    @Order(8)
    void aTextWithSomethingWrongIsNotWrittenAndSaysWhere() {
        String wrong = TEXT.replace("if chosen", "if the reviewer agrees");
        assertTrue(save(wrong, TEXT).startsWith("The process was not written. \"the reviewer agrees\" is not a condition"), save(wrong, TEXT));
        assertEquals(2, processVersions());
    }

    // ── A mistake that was saved, and its repair ────────────────────────────

    /** What the knowledge base has when these begin: the renamed step, and the drawing moved twice. */
    private static final String STORED = MOVED.replace("accepted at 357,214", "accepted at 357,218");
    private static final String BROKEN = STORED.replaceFirst("(?m)^ *end stopped:.*\\n", "");

    private static BpmnFault.MissingStep missing() {
        return (BpmnFault.MissingStep) BpmnText.read(BROKEN).problems().getFirst().fault();
    }

    @Test
    @Order(9)
    void aSavedMistakeWritesNothingAndTheStepCanBePutBackFromTheKnowledgeBase() {
        assertEquals("The process was not written. The arrow from \u201cIs a round left?\u201d goes to a step that is not there: stopped.",
                save(BROKEN, STORED));
        BpmnDiagram stored = StoredProcess.read(BpmnText.read(BROKEN).diagram(), view).orElseThrow();
        assertEquals(STORED, BpmnFixes.putBack(BROKEN, missing(), stored).orElseThrow());
        assertTrue(save(STORED, BROKEN, earlier(false, BROKEN, STORED)).endsWith("nothing was written."));
        assertEquals(2, processVersions());
    }

    @Test
    @Order(10)
    void aRepairOfABlockThatNeverStatedTheProcessDoesNotReplaceIt() {
        String repaired = BpmnFixes.removeFlows(BROKEN, missing());
        assertTrue(save(repaired, BROKEN).contains("already has a different process in the knowledge base"));
        assertTrue(save(repaired, BROKEN, earlier(false, BROKEN, TEXT, STORED)).contains("already has a different process"),
                "the last text without a mistake states another process");
        assertEquals(2, processVersions());
    }

    @Test
    @Order(11)
    void aRepairRevisesTheProcessThatTheBlockStatedBeforeTheMistake() {
        String repaired = BpmnFixes.removeFlows(BROKEN, missing());
        assertEquals("Wrote a new version of the process Review of a draft and its drawing; uncommitted, commit to keep it.",
                save(repaired, BROKEN, earlier(false, BROKEN, STORED)));
        assertEquals(3, processVersions());
        assertEquals("Drawn from the knowledge base.\nThe only arrow from \u201cIs a round left?\u201d has a condition. The process does not "
                + "say what happens when it does not hold.", standing(repaired));
    }

    @Test
    @Order(12)
    void aRepairRevisesTheVersionTheBlockWroteAndNobodyHasCommitted() {
        String again = BpmnFixes.addEnd(BROKEN, missing(), "Given up");
        assertTrue(save(again, BROKEN, earlier(true)).startsWith("Rewrote the process Review of a draft and its drawing"));
        assertEquals(3, processVersions());
        assertEquals("Drawn from the knowledge base.", standing(again));
        commit();
    }
}
