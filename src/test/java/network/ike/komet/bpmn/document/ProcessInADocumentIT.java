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
import dev.ikm.tinkar.coordinate.Coordinates;
import dev.ikm.tinkar.coordinate.edit.EditCoordinateRecord;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.load.LoadEntitiesFromProtobufFile;
import dev.ikm.tinkar.entity.transaction.StampedWriter;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.terms.KernelConcept;
import dev.ikm.tinkar.terms.State;
import network.ike.docs.bpmn.BpmnDiagram;
import network.ike.docs.bpmn.BpmnFault;
import network.ike.docs.bpmn.BpmnFixes;
import network.ike.docs.bpmn.BpmnText;
import network.ike.komet.bpmn.ProcessConcept;
import network.ike.komet.bpmn.ProcessPattern;
import network.ike.komet.document.BlockKnowledge;
import network.ike.komet.document.DocumentEditor;
import network.ike.komet.document.GitDocumentExporter;
import network.ike.komet.document.GitDocumentMaterializer;
import network.ike.komet.document.GitDocumentMaterializer.StoredBlock;
import network.ike.komet.document.GitDocumentMaterializer.StoredDocument;
import network.ike.komet.document.StructuredBlockKind;
import network.ike.komet.document.StructuredBlockKind.Written;
import network.ike.komet.document.StructuredBlocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A process in an IKE Document, edited as the card edits it: a person deletes the line of a step
 * and saves, corrects the process by one of the changes offered, and may discard that again. What
 * the knowledge base has follows the document each time.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProcessInADocumentIT {

    private static final File PB_STARTER_DATA = new File("target/data/ike-starter-set-reasoned-pb.zip");

    @TempDir
    Path root;

    private EditCoordinateRecord edit;
    private ViewCalculator view;
    private int count;

    // of the document of one test
    private PublicId process;
    private PublicId anchor;
    private long block;
    private Path folder;
    private int commits;
    private String whole;
    private String broken;

    @BeforeAll
    void startStore() {
        PrimitiveData.selectControllerByName("Load Memory-Only 64-bit Store");
        PrimitiveData.start();
        new LoadEntitiesFromProtobufFile(PB_STARTER_DATA).compute();
        StampedWriter terms = StampedWriter.open("The terms of a process", State.ACTIVE, 1_000_000L, KernelConcept.USER,
                KernelConcept.PRIMORDIAL_MODULE, KernelConcept.DEVELOPMENT_PATH);
        for (ProcessConcept concept : ProcessConcept.values()) {
            terms.concept(concept.publicId());
        }
        terms.pattern(ProcessPattern.PROCESS_DEFINITION_PATTERN.publicId(), ProcessConcept.PROCESS_DEFINITION, ProcessConcept.PROCESS_STRUCTURE,
                StampedWriter.field(ProcessConcept.PROCESS_CONTENT, ProcessConcept.PROCESS_STRUCTURE, KernelConcept.DITREE_FIELD));
        terms.pattern(ProcessPattern.DIAGRAM_LAYOUT_PATTERN.publicId(), ProcessConcept.DIAGRAM_LAYOUT, ProcessConcept.LAYOUT_STRUCTURE,
                StampedWriter.field(ProcessConcept.LAYOUT_CONTENT, ProcessConcept.LAYOUT_STRUCTURE, KernelConcept.DITREE_FIELD));
        terms.commit();
        edit = Coordinates.Edit.Default();
        view = Calculators.View.Default();
    }

    @AfterAll
    void stopStore() {
        PrimitiveData.stop();
    }

    /** A document of its own with the trial process, about a concept of its own, which its block has written and nobody has published. */
    @BeforeEach
    void aDocumentWithAProcess() throws Exception {
        String name = "review-" + ++count;
        PublicId[] concepts = new PublicId[3];
        StampedWriter terms = StampedWriter.open("The concepts of " + name, State.ACTIVE, 2_000_000L + count, KernelConcept.USER,
                KernelConcept.PRIMORDIAL_MODULE, KernelConcept.DEVELOPMENT_PATH);
        for (int i = 0; i < concepts.length; i++) {
            concepts[i] = PublicIds.of(UUID.nameUUIDFromBytes((name + i).getBytes(StandardCharsets.UTF_8)));
            terms.concept(concepts[i]);
        }
        terms.commit();
        process = concepts[0];
        String text;
        try (InputStream in = ProcessInADocumentIT.class.getResourceAsStream("/review.txt")) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        text = text.replace("k:TrialReview[", "k:uuid=" + concepts[0].asUuidArray()[0] + "[")
                .replace("k:DraftWriting[", "k:uuid=" + concepts[1].asUuidArray()[0] + "[")
                .replace("k:DraftReview[", "k:uuid=" + concepts[2].asUuidArray()[0] + "[").stripTrailing();
        anchor = document(name, text);
        block = GitDocumentMaterializer.load(anchor, true).orElseThrow().blocks().values().stream()
                .filter(stored -> stored.parameters().startsWith("[bpmn")).findFirst().map(StoredBlock::nid).orElseThrow();
        whole = text.replace(": Reviewer decides", ": The reviewer decides");
        broken = whole.replaceFirst("(?m)^ *end stopped:.*\\n", "");
        assertTrue(save(whole).message().startsWith("Wrote the process"));
        commit();
        assertEquals(Optional.of(BpmnText.read(whole).diagram()), stored());
    }

    /** What the card's Save of a block does: the text, and then what it states. */
    private Written save(String content) {
        StoredDocument document = GitDocumentMaterializer.load(anchor, true).orElseThrow();
        StoredBlock stored = document.blocks().get(block);
        StructuredBlockKind.Source source = StructuredBlocks.source(document, stored);
        String text = source.withContent(content);
        DocumentEditor.editBlock(anchor, block, text, edit);
        return BlockKnowledge.write(anchor, StructuredBlocks.kindOf(stored).orElseThrow(), StructuredBlockKind.Source.of(text), block,
                Optional.of(String.join("\n", source.lines())), view, edit).orElseThrow();
    }

    /** The Commit of the bar under the document: the text goes to git, and nothing the blocks stated is published. */
    private void commit() throws Exception {
        Path file = folder.resolve("review.adoc");
        Files.writeString(file, GitDocumentExporter.export(anchor, true).orElseThrow().text());
        git(folder, "add", "review.adoc");
        git(folder, "commit", "-q", "--no-gpg-sign", "--date=2026-03-0" + count + "T13:0" + ++commits + ":00", "-m", "Edit the process");
        GitDocumentMaterializer.materialize(folder, file);
        assertTrue(DocumentEditor.settle(anchor).settled());
        assertTrue(DocumentEditor.pending(anchor).isEmpty());
    }

    private void discard() {
        assertTrue(DocumentEditor.cancel(anchor));
        BlockKnowledge.restate(anchor, view, edit);
    }

    private void publish() {
        for (PublicId semantic : List.of(StoredProcess.definitionId(process), StoredProcess.layoutId(process))) {
            SemanticEntityVersion head = (SemanticEntityVersion) view.latest(PrimitiveData.nid(semantic)).get();
            if (head.uncommitted()) {
                Transaction.forVersion(head).orElseThrow().commit();
            }
        }
    }

    private String text() {
        StoredDocument document = GitDocumentMaterializer.load(anchor, true).orElseThrow();
        return StructuredBlocks.source(document, document.blocks().get(block)).content();
    }

    /** The process in the knowledge base, with the words the whole text has for its concepts. */
    private Optional<BpmnDiagram> stored() {
        return StoredProcess.read(BpmnText.read(whole).diagram(), view);
    }

    private String fixed() {
        return BpmnFixes.removeFlows(broken, (BpmnFault.MissingStep) BpmnText.read(broken).problems().getFirst().fault());
    }

    private void assertStored(String content) {
        assertEquals(Optional.of(BpmnText.read(content).diagram()), stored());
    }

    @Test
    void aMistakeAndItsFixInOneEditAreDiscardedTogether() {
        assertTrue(save(broken).message().startsWith("The process was not written. The arrow from"));
        assertStored(whole);
        assertTrue(save(fixed()).message().startsWith("Rewrote the process"));
        assertStored(fixed());
        discard();
        assertEquals(whole, text());
        assertStored(whole);
    }

    @Test
    void aFixDiscardedAfterTheMistakeWasCommittedLeavesTheProcessAsItWasBeforeTheMistake() throws Exception {
        save(broken);
        commit();
        save(fixed());
        assertStored(fixed());
        discard();
        assertEquals(broken, text(), "the text goes back to the mistake that was committed");
        assertStored(whole);
        // and the step is still there to be put back
        BpmnFault.MissingStep missing = (BpmnFault.MissingStep) BpmnText.read(text()).problems().getFirst().fault();
        save(BpmnFixes.putBack(text(), missing, stored().orElseThrow()).orElseThrow());
        assertEquals(whole, text());
        assertStored(whole);
    }

    @Test
    void aFixRevisesAProcessThatWasPublishedBeforeTheMistake() throws Exception {
        publish();
        save(broken);
        commit();
        assertTrue(save(fixed()).message().startsWith("Wrote a new version of the process"));
        assertStored(fixed());
        discard();
        assertStored(whole);
    }

    @Test
    void aFixIsKeptOutWhereSomethingElseChangedTheProcessSince() throws Exception {
        publish();
        save(broken);
        commit();
        String elsewhere = whole.replace(": Accepted", ": Accepted as it is");
        StoredProcess.write(elsewhere, view, edit, new network.ike.komet.document.LocalConcepts.Context(false,
                network.ike.komet.document.LocalConcepts.Names.NONE, Optional.of(whole)), java.util.OptionalLong.empty(), StoredProcess.Earlier.NONE);
        publish();
        assertStored(elsewhere);
        String told = save(fixed()).message();
        assertTrue(told.contains("already has a different process in the knowledge base"), told);
        assertStored(elsewhere);
        assertFalse(DocumentEditor.pending(anchor).isEmpty());
    }

    @Test
    void aNewStepIsWrittenWhenItHasAPlaceAndDiscardTakesBothBack() throws Exception {
        publish();
        String written = whole.replace("    end accepted: Accepted\n", "    end accepted: Accepted\n    end later: Put off\n")
                .replace("      then again @id=check-again", "      then later when \"Later\" if chosen\n      then again @id=check-again");
        assertTrue(save(written).message().startsWith("The process was not written. "));
        assertStored(whole);
        String placed = BpmnFixes.place(text()).orElseThrow().text();
        assertTrue(save(placed).message().startsWith("Wrote a new version of the process"));
        assertStored(placed);
        assertEquals("Put off", stored().orElseThrow().step("later").name());
        discard();
        assertEquals(whole, text());
        assertStored(whole);
    }

    private PublicId document(String name, String process) throws Exception {
        Path dir = Files.createDirectories(root.resolve(name));
        folder = dir;
        git(dir, "init", "-q", "-b", "main");
        git(dir, "config", "user.name", "author");
        git(dir, "config", "user.email", "author@example.test");
        git(dir, "config", "commit.gpgsign", "false");
        Files.writeString(dir.resolve("review.adoc"), """
                :topic-id: %s
                = Review of a draft

                A paragraph before it.

                .The review
                [bpmn,id=trial-review]
                ----
                %s
                ----

                A paragraph after it.
                """.formatted(name, "PROCESS").replace("PROCESS", process));
        git(dir, "add", "review.adoc");
        git(dir, "commit", "-q", "--no-gpg-sign", "--date=2026-03-0" + count + "T12:00:00", "-m", "Add the document");
        return GitDocumentMaterializer.materialize(dir, dir.resolve("review.adoc")).anchor();
    }

    private static void git(Path dir, String... args) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process running = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start();
        String out = new String(running.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (running.waitFor() != 0) {
            throw new IOException("git " + String.join(" ", args) + " failed: " + out);
        }
    }
}
