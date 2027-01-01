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
import dev.ikm.tinkar.common.service.PrimitiveData;
import dev.ikm.tinkar.coordinate.edit.EditCoordinate;
import dev.ikm.tinkar.coordinate.stamp.calculator.Latest;
import dev.ikm.tinkar.coordinate.view.calculator.ViewCalculator;
import dev.ikm.tinkar.entity.EntityService;
import dev.ikm.tinkar.entity.PublicIdentifierRecord;
import dev.ikm.tinkar.entity.RecordListBuilder;
import dev.ikm.tinkar.entity.SemanticEntityVersion;
import dev.ikm.tinkar.entity.SemanticRecord;
import dev.ikm.tinkar.entity.SemanticRecordBuilder;
import dev.ikm.tinkar.entity.SemanticVersionRecordBuilder;
import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.transaction.Transaction;
import dev.ikm.tinkar.terms.State;
import network.ike.docs.bpmn.BpmnConcept;
import network.ike.docs.bpmn.BpmnDiagram;
import network.ike.docs.bpmn.BpmnPool;
import network.ike.docs.bpmn.BpmnStep;
import network.ike.docs.bpmn.BpmnText;
import network.ike.komet.bpmn.BpmnBlocks;
import network.ike.komet.bpmn.BpmnExpression;
import network.ike.komet.bpmn.ProcessPattern;
import network.ike.komet.document.KonceptTokens;
import network.ike.komet.document.LocalConcepts;
import network.ike.komet.document.SemanticVersions;
import network.ike.komet.document.StructuredBlockKind.Written;
import org.eclipse.collections.api.factory.Lists;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.Stream;

/**
 * The process of a {@code [bpmn]} block in the knowledge base: one semantic with the process and
 * one with its drawing, both about the process concept. A block's text is compared with them as a
 * process, so what differs is what a person would see differ, and each of the two gets a version
 * only when it does.
 *
 * <p>A concept is found as the other blocks find theirs: by the public id its token gives
 * ({@code k:uuid=...[Label]}), or else by its label, which is its fully qualified name. A concept
 * that the knowledge base lacks is not written here; the process waits for it.
 */
final class StoredProcess {

    private StoredProcess() {
    }

    /** The identity of the process of a concept: one process per concept, as its name is one concept. */
    static PublicId definitionId(PublicId concept) {
        return LocalConcepts.derived(concept, "bpmn-process-definition");
    }

    /** The identity of the drawing of a concept's process. */
    static PublicId layoutId(PublicId concept) {
        return LocalConcepts.derived(concept, "bpmn-diagram-layout");
    }

    // ── The concepts a text names ───────────────────────────────────────────

    /** The concepts of one text, each found once; those the knowledge base lacks are kept by their labels. */
    private static final class Found implements BpmnBlocks.Concepts {
        private final Map<BpmnConcept, Long> nids = new LinkedHashMap<>();
        private final Map<Long, BpmnConcept> tokens = new HashMap<>();
        private final Map<BpmnConcept, String> missing = new LinkedHashMap<>();
        private final ViewCalculator view;

        Found(BpmnDiagram diagram, ViewCalculator view) {
            this.view = view;
            find(diagram.process().concept());
            for (BpmnPool pool : diagram.process().pools()) {
                find(pool.link());
                find(pool.concept());
                for (BpmnStep step : pool.allSteps()) {
                    find(step.link());
                    find(step.concept());
                    find(step.request());
                }
            }
        }

        private void find(BpmnConcept token) {
            if (token == null || nids.containsKey(token) || missing.containsKey(token)) {
                return;
            }
            String name = token.label();
            Optional<PublicId> concept = byPublicId(token).or(() -> name.isBlank()
                    ? Optional.empty() : Optional.of(LocalConcepts.identity(name, view)));
            if (concept.isPresent() && SemanticVersions.exists(concept.get(), view)) {
                long nid = PrimitiveData.nid(concept.get());
                nids.put(token, nid);
                tokens.putIfAbsent(nid, token);
            } else {
                missing.put(token, name.isBlank() ? token.key() : name);
            }
        }

        private static Optional<PublicId> byPublicId(BpmnConcept token) {
            return KonceptTokens.find("k:" + token.key()).stream().findFirst()
                    .map(found -> KonceptTokens.publicId(found.kind(), found.id()));
        }

        @Override
        public OptionalLong nid(BpmnConcept token) {
            Long nid = nids.get(token);
            return nid == null ? OptionalLong.empty() : OptionalLong.of(nid);
        }

        @Override
        public BpmnConcept token(long nid) {
            BpmnConcept token = tokens.get(nid);
            return token != null ? token : new BpmnConcept("uuid=" + PrimitiveData.publicId(nid).asUuidArray()[0],
                    view.getDescriptionTextOrNid(nid), null);
        }
    }

    /**
     * The concepts that a text names and the knowledge base lacks, for which its process waits.
     *
     * @param text the process as the text has it
     * @param view the view its concepts are found under
     * @return their names in the order of the text, or the key of one that has no name; empty when none is missing
     */
    static List<String> missing(BpmnDiagram text, ViewCalculator view) {
        return List.copyOf(new Found(text, view).missing.values());
    }

    // ── Reading ─────────────────────────────────────────────────────────────

    /**
     * The process that the knowledge base has under the concept of a text's process.
     *
     * @param text  the process as the text has it
     * @param view  the view it is read under
     * @return the stored process with its drawing; empty when the knowledge base has none
     */
    static Optional<BpmnDiagram> read(BpmnDiagram text, ViewCalculator view) {
        Found concepts = new Found(text, view);
        OptionalLong concept = concepts.nid(text.process().concept());
        return concept.isEmpty() ? Optional.empty() : read(PrimitiveData.publicId(concept.getAsLong()), text, concepts);
    }

    private static Optional<BpmnDiagram> read(PublicId concept, BpmnDiagram text, Found concepts) {
        Optional<DiTreeEntity> definition = tree(definitionId(concept), concepts.view);
        Optional<DiTreeEntity> layout = tree(layoutId(concept), concepts.view);
        if (definition.isEmpty() || layout.isEmpty()) {
            return Optional.empty();
        }
        var process = BpmnBlocks.process(new BpmnExpression(definition.get()), text.process().concept(), concepts);
        return Optional.of(new BpmnDiagram(process, BpmnBlocks.layout(process, layout.get())));
    }

    private static Optional<DiTreeEntity> tree(PublicId semantic, ViewCalculator view) {
        if (!SemanticVersions.exists(semantic, view)) {
            return Optional.empty();
        }
        Latest<SemanticEntityVersion> latest = view.latest(PrimitiveData.nid(semantic));
        return latest.isPresent() && latest.get().fieldValues().get(0) instanceof DiTreeEntity tree ? Optional.of(tree) : Optional.empty();
    }

    // ── Writing ─────────────────────────────────────────────────────────────

    /**
     * Writes the process a block states, and its drawing, as uncommitted versions, each only when
     * it differs from what the knowledge base has.
     *
     * @param content the block's text
     * @param view    the view its concepts and its earlier versions are read under
     * @param edit    whose change it is, and on which path
     * @param context how the block stands to its document, with the block's text before this edit
     * @param module  the document's module, for a first version; empty for the edit's own
     * @param earlier what the block stated before, when its text before this edit has a mistake
     * @return what the write came to
     */
    static Written write(String content, ViewCalculator view, EditCoordinate edit, LocalConcepts.Context context, OptionalLong module, Earlier earlier) {
        String notWritten = "The process was not written: ";
        BpmnText.Parsed parsed = BpmnText.read(content);
        if (!parsed.sound()) {
            // the block shows each mistake under its drawing, with the line the document has it on
            int more = parsed.problems().size() - 1;
            return Written.of("The process was not written. " + parsed.problems().getFirst().message()
                    + (more == 0 ? "" : more == 1 ? " There is 1 more mistake." : " There are " + more + " more mistakes."));
        }
        BpmnDiagram diagram = parsed.diagram();
        Found concepts = new Found(diagram, view);
        if (!concepts.missing.isEmpty()) {
            return Written.of(notWritten + "the knowledge base has no concept "
                    + String.join(", ", concepts.missing.values().stream().map(name -> "\u201c" + name + "\u201d").toList())
                    + ". The text of the process is saved.");
        }
        long conceptNid = concepts.nid(diagram.process().concept()).orElseThrow();
        PublicId concept = PrimitiveData.publicId(conceptNid);
        String name = diagram.process().concept().label().isEmpty()
                ? view.getDescriptionTextOrNid(conceptNid) : diagram.process().concept().label();
        Transaction made = null;
        try {
            DiTreeEntity process = BpmnBlocks.tree(diagram.process(), concepts);
            DiTreeEntity layout = BpmnBlocks.layoutTree(diagram.process(), diagram.layout());
            Optional<BpmnDiagram> head = read(concept, diagram, concepts);
            if (head.isEmpty()) {
                made = Transaction.make("Process of " + name);
                long stamp = made.getStamp(State.ACTIVE, edit.getAuthorNidForChanges(),
                        module.orElse(edit.getDefaultModuleNid()), edit.getDefaultPathNid()).nid();
                first(made, stamp, definitionId(concept), ProcessPattern.PROCESS_DEFINITION_PATTERN, conceptNid, process);
                first(made, stamp, layoutId(concept), ProcessPattern.DIAGRAM_LAYOUT_PATTERN, conceptNid, layout);
                return Written.of("Wrote the process " + name + " as its first version; uncommitted, commit to keep it.");
            }
            boolean processDiffers = !head.get().process().equals(diagram.process());
            boolean layoutDiffers = !head.get().layout().equals(diagram.layout());
            if (!processDiffers && !layoutDiffers) {
                return Written.of("The process " + name + " is already in the knowledge base as this block states it; nothing was written.");
            }
            if (!revises(concept, view, context, earlier)) {
                return Written.of(notWritten + "\u201c" + name + "\u201d already has a different process in the knowledge base, and this block "
                        + "did not state it. If they are the same process, keep one of them; if not, give this process a more specific name.");
            }
            boolean replaced = false;
            if (processDiffers) {
                var versioned = SemanticVersions.version(PrimitiveData.nid(definitionId(concept)), ProcessPattern.PROCESS_DEFINITION_PATTERN.nid(),
                        Lists.immutable.of(process), view, edit, "process", context.shared());
                if (versioned.refusal().isPresent()) {
                    return new Written(versioned.refusal().get(), versioned.blocked());
                }
                replaced = versioned.replacedPending();
            }
            if (layoutDiffers) {
                var versioned = SemanticVersions.version(PrimitiveData.nid(layoutId(concept)), ProcessPattern.DIAGRAM_LAYOUT_PATTERN.nid(),
                        Lists.immutable.of(layout), view, edit, "drawing", context.shared());
                if (versioned.refusal().isPresent()) {
                    return new Written(versioned.refusal().get(), versioned.blocked());
                }
                replaced |= versioned.replacedPending();
            }
            String what = processDiffers && layoutDiffers ? "process " + name + " and its drawing"
                    : processDiffers ? "process " + name : "drawing of " + name;
            return Written.of((replaced ? "Rewrote the " + what + " in the uncommitted version" : "Wrote a new version of the " + what)
                    + "; uncommitted, commit to keep it.");
        } catch (RuntimeException e) {
            if (made != null) {
                made.cancel();
            }
            return Written.of(notWritten + e.getMessage());
        }
    }

    /**
     * What a block stated before the edit that left its text with a mistake. A person may save such
     * a text, which writes no process, and correct it later: the correction then revises the
     * process that the block stated last.
     */
    interface Earlier {

        /** A block of which nothing earlier is known. */
        Earlier NONE = new Earlier() {
            @Override
            public boolean wrote(PublicId component) {
                return false;
            }

            @Override
            public Stream<String> texts() {
                return Stream.empty();
            }
        };

        /** Whether the block wrote the version of a component that is not yet committed. */
        boolean wrote(PublicId component);

        /** The text of the process at each commit of the document, the latest first. */
        Stream<String> texts();
    }

    /** Whether the block stated, before this edit, what the knowledge base has: then the edit revises it. */
    private static boolean revises(PublicId concept, ViewCalculator view, LocalConcepts.Context context, Earlier earlier) {
        Optional<BpmnText.Parsed> before = context.previous().map(BpmnText::read);
        if (before.isEmpty() || before.get().sound()) {
            return before.isPresent() && stated(concept, before.get().diagram(), view);
        }
        return earlier.wrote(definitionId(concept)) || earlier.wrote(layoutId(concept))
                || earlier.texts().map(BpmnText::read).filter(BpmnText.Parsed::sound).findFirst()
                        .filter(last -> stated(concept, last.diagram(), view)).isPresent();
    }

    /**
     * Whether a text states what the knowledge base has. The stored process is read with that text's
     * own words for its concepts, since the text being saved may no longer name them all.
     */
    private static boolean stated(PublicId concept, BpmnDiagram text, ViewCalculator view) {
        return read(concept, text, new Found(text, view)).filter(text::equals).isPresent();
    }

    private static void first(Transaction transaction, long stamp, PublicId id, ProcessPattern pattern, long about, DiTreeEntity value) {
        PublicIdentifierRecord identifier = PublicIdentifierRecord.make(id);
        RecordListBuilder<dev.ikm.tinkar.entity.SemanticVersionRecord> versions = RecordListBuilder.make();
        SemanticRecord semantic = SemanticRecordBuilder.builder()
                .nid(EntityService.get().nidForSemantic(pattern.publicId(), id))
                .mostSignificantBits(identifier.mostSignificantBits())
                .leastSignificantBits(identifier.leastSignificantBits())
                .additionalUuidLongs(identifier.additionalUuidLongs())
                .patternNid(pattern.nid())
                .referencedComponentNid(about)
                .versions(versions)
                .build();
        versions.add(SemanticVersionRecordBuilder.builder()
                .chronology(semantic)
                .stampNid(stamp)
                .fieldValues(Lists.immutable.of(value))
                .build());
        SemanticRecord written = SemanticRecordBuilder.builder(semantic).versions(versions.toImmutable()).build();
        transaction.addComponent(written);
        EntityService.get().putEntity(written);
    }
}
