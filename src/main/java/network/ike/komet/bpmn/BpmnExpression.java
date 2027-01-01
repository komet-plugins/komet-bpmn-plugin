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

import dev.ikm.tinkar.entity.graph.DiTreeEntity;
import dev.ikm.tinkar.entity.graph.adaptor.profile.ProfileFinding;
import dev.ikm.tinkar.entity.graph.adaptor.profile.ProfiledTree;
import dev.ikm.tinkar.entity.graph.adaptor.profile.ProfiledTreeFactory;
import dev.ikm.tinkar.entity.graph.adaptor.profile.VertexKinds;
import network.ike.docs.bpmn.BpmnStepKind;
import network.ike.komet.bpmn.BpmnElement.Condition;
import network.ike.komet.bpmn.BpmnElement.ConditionKind;
import network.ike.komet.bpmn.BpmnElement.Lane;
import network.ike.komet.bpmn.BpmnElement.MessageFlow;
import network.ike.komet.bpmn.BpmnElement.Participant;
import network.ike.komet.bpmn.BpmnElement.SequenceFlow;
import network.ike.komet.bpmn.BpmnElement.Step;
import network.ike.komet.bpmn.BpmnElement.Whole;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.list.primitive.ImmutableIntList;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * A process read from the tree that stores it, the one way that code reads a process
 * (IKE-Network/ike-issues#1522). The tree is the truth, and this class only reads it.
 *
 * <p>The tree is one field of a semantic of {@link ProcessPattern#PROCESS_DEFINITION_PATTERN}.
 * Every edge is containment, and a flow names the element it reaches. The tree may come from a
 * knowledge base or from anywhere else that gives a {@link DiTreeEntity}, such as a kourier.
 *
 * <p>{@link #check()} says whether the tree is a process at all. {@link #checkDirects()} says
 * whether a kernel can direct work from it.
 */
public final class BpmnExpression extends ProfiledTree<BpmnElement> {

    private final Map<String, Integer> byIdentifier = new HashMap<>();

    /**
     * Reads a tree as a process.
     *
     * @param source the stored tree
     */
    public BpmnExpression(DiTreeEntity source) {
        super(source, kinds());
        for (BpmnElement element : nodes()) {
            text(element.vertexIndex(), ProcessConcept.ELEMENT_IDENTIFIER)
                    .ifPresent(identifier -> byIdentifier.putIfAbsent(identifier, element.vertexIndex()));
        }
    }

    /**
     * What attaches this reading to a stored tree, which then keeps it.
     *
     * @return the factory for {@code tree.adapt}
     */
    public static ProfiledTreeFactory<BpmnExpression> factory() {
        return new ProfiledTreeFactory<>(BpmnExpression::new);
    }

    private static VertexKinds<BpmnElement> kinds() {
        return VertexKinds.<BpmnElement>builder()
                .kind(ProcessConcept.PROCESS.nid(), (tree, index) -> new Whole((BpmnExpression) tree, index))
                .kind(ProcessConcept.PARTICIPANT.nid(), (tree, index) -> new Participant((BpmnExpression) tree, index))
                .kind(ProcessConcept.LANE.nid(), (tree, index) -> new Lane((BpmnExpression) tree, index))
                .kind(ProcessConcept.ACTIVITY.nid(), (tree, index) -> new BpmnElement.Activity((BpmnExpression) tree, index))
                .kind(ProcessConcept.EVENT.nid(), (tree, index) -> new BpmnElement.Event((BpmnExpression) tree, index))
                .kind(ProcessConcept.GATEWAY.nid(), (tree, index) -> new BpmnElement.Gateway((BpmnExpression) tree, index))
                .kind(ProcessConcept.SEQUENCE_FLOW.nid(), (tree, index) -> new SequenceFlow((BpmnExpression) tree, index))
                .kind(ProcessConcept.MESSAGE_FLOW.nid(), (tree, index) -> new MessageFlow((BpmnExpression) tree, index))
                .kind(ProcessConcept.FLOW_CONDITION.nid(), (tree, index) -> new Condition((BpmnExpression) tree, index))
                .build();
    }

    // ── Reading ──────────────────────────────────────────────────────────────

    /**
     * The process itself.
     *
     * @return the root; empty when the root is something else, which is a finding
     */
    public Optional<Whole> whole() {
        return root().filter(Whole.class::isInstance).map(Whole.class::cast);
    }

    /**
     * The parties of the process, in the order of the text.
     *
     * @return the participants
     */
    public ImmutableList<Participant> participants() {
        return children(rootIndex(), Participant.class);
    }

    /**
     * Every step of the process, in the order of the text.
     *
     * @return the steps
     */
    public ImmutableList<Step> steps() {
        return nodesOfType(Step.class);
    }

    /**
     * The element of an identifier.
     *
     * @param identifier the element identifier
     * @return the element; empty when the process has none of that identifier
     */
    public Optional<BpmnElement> element(String identifier) {
        return Optional.ofNullable(byIdentifier.get(identifier)).flatMap(this::node);
    }

    /**
     * The step of an identifier.
     *
     * @param identifier the element identifier
     * @return the step; empty when the process has no such step
     */
    public Optional<Step> step(String identifier) {
        return element(identifier).filter(Step.class::isInstance).map(Step.class::cast);
    }

    /** The element that contains a vertex. */
    Optional<BpmnElement> parent(int vertexIndex) {
        OptionalInt parent = parentIndex(vertexIndex);
        return parent.isEmpty() || parent.getAsInt() < 0 ? Optional.empty() : node(parent.getAsInt());
    }

    /** The party that a vertex is in, or is. */
    Optional<Participant> participantOf(int vertexIndex) {
        Optional<BpmnElement> element = node(vertexIndex);
        while (element.isPresent() && !(element.get() instanceof Participant)) {
            element = parent(element.get().vertexIndex());
        }
        return element.map(Participant.class::cast);
    }

    /** A property that is a text. */
    Optional<String> text(int vertexIndex, ProcessConcept key) {
        Object value = vertex(vertexIndex).propertyFast(key.nid());
        return switch (value) {
            case null -> Optional.empty();
            case String text -> Optional.of(text);
            default -> throw new IllegalStateException("vertex " + vertexIndex + ": " + key.name() + " is not a text: " + value);
        };
    }

    /** A property that is a whole number. */
    OptionalInt wholeNumber(int vertexIndex, ProcessConcept key) {
        Object value = vertex(vertexIndex).propertyFast(key.nid());
        return switch (value) {
            case null -> OptionalInt.empty();
            case Integer number -> OptionalInt.of(number);
            case Long number -> OptionalInt.of(Math.toIntExact(number));
            default -> throw new IllegalStateException("vertex " + vertexIndex + ": " + key.name() + " is not a whole number: " + value);
        };
    }

    // ── Whether the tree is a process ─────────────────────────────────────────

    /**
     * What keeps the tree from being a process: an element in a place where it cannot be, an
     * identifier that is missing or used twice, a flow that reaches nothing, a condition that
     * cannot be read.
     *
     * @return the findings; empty when the tree is a process
     */
    @Override
    public ImmutableList<ProfileFinding> check() {
        MutableList<ProfileFinding> findings = Lists.mutable.empty();
        checkProfiled(findings);
        if (whole().isEmpty()) {
            findings.add(ProfileFinding.ofTree("the root is not a process"));
        }
        for (BpmnElement element : nodes()) {
            checkPlace(findings, element);
            checkIdentifier(findings, element);
            checkOrder(findings, element);
            switch (element) {
                case Step step -> checkStep(findings, step);
                case SequenceFlow flow -> checkSequenceFlow(findings, flow);
                case MessageFlow flow -> checkMessageFlow(findings, flow);
                case Condition condition -> checkCondition(findings, condition);
                case Whole whole -> { }
                case Participant participant -> { }
                case Lane lane -> { }
            }
        }
        return findings.toImmutable();
    }

    private void checkPlace(MutableList<ProfileFinding> findings, BpmnElement element) {
        if (element.vertexIndex() == rootIndex()) {
            return;
        }
        BpmnElement parent = parent(element.vertexIndex()).orElse(null);
        boolean fits = switch (element) {
            case Whole whole -> false;
            case Participant participant -> parent instanceof Whole;
            case Lane lane -> parent instanceof Participant;
            case Step step -> parent instanceof BpmnElement.Holder;
            case SequenceFlow flow -> parent instanceof Step;
            case MessageFlow flow -> parent instanceof BpmnElement.Sender;
            case Condition condition -> parent instanceof SequenceFlow;
        };
        if (!fits) {
            findings.add(new ProfileFinding(element.vertexIndex(), words(element) + " is not in a place where one can be"));
        }
    }

    private void checkIdentifier(MutableList<ProfileFinding> findings, BpmnElement element) {
        if (element instanceof Condition) {
            return;
        }
        if (element.identifier().isEmpty()) {
            findings.add(new ProfileFinding(element.vertexIndex(), words(element) + " has no element identifier"));
        } else if (byIdentifier.get(element.identifier()) != element.vertexIndex()) {
            findings.add(new ProfileFinding(element.vertexIndex(), words(element) + " has the identifier of another element"));
        }
    }

    /**
     * The order of a step's ways is the order of the text, and a kernel depends on it. The
     * vertices are numbered in that order, so the two orders of a tree must agree.
     */
    private void checkOrder(MutableList<ProfileFinding> findings, BpmnElement element) {
        ImmutableIntList children = childIndexes(element.vertexIndex());
        for (int i = 1; i < children.size(); i++) {
            if (children.get(i) < children.get(i - 1)) {
                findings.add(new ProfileFinding(element.vertexIndex(),
                        words(element) + " has its parts in another order than their numbers"));
                return;
            }
        }
    }

    private void checkStep(MutableList<ProfileFinding> findings, Step step) {
        if (step.kind().isEmpty()) {
            findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " has no kind that this reader knows"));
        }
        if (step.requestTopic().isPresent() && !isDoneByAPerson(step)) {
            findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " asks a request, and no person does it"));
        }
        if (step.outgoing().count(SequenceFlow::otherwise) > 1) {
            findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " has more than one default way"));
        }
    }

    private void checkSequenceFlow(MutableList<ProfileFinding> findings, SequenceFlow flow) {
        if (!(flow.target().orElse(null) instanceof Step target)) {
            findings.add(new ProfileFinding(flow.vertexIndex(),
                    words(flow) + " reaches \"" + flow.targetIdentifier() + "\", which is no step of the process"));
        } else if (!participantOf(flow.vertexIndex()).equals(target.participant())) {
            findings.add(new ProfileFinding(flow.vertexIndex(), words(flow) + " reaches a step of another pool"));
        }
        int conditions = children(flow.vertexIndex(), Condition.class).size();
        if (conditions > 1) {
            findings.add(new ProfileFinding(flow.vertexIndex(), words(flow) + " has more than one condition"));
        }
        if (conditions > 0 && flow.otherwise()) {
            findings.add(new ProfileFinding(flow.vertexIndex(), words(flow) + " is the default way and has a condition"));
        }
    }

    private void checkMessageFlow(MutableList<ProfileFinding> findings, MessageFlow flow) {
        BpmnElement target = flow.target().orElse(null);
        if (!(target instanceof Step || target instanceof Participant)) {
            findings.add(new ProfileFinding(flow.vertexIndex(),
                    words(flow) + " reaches \"" + flow.targetIdentifier() + "\", which is no step and no pool of the process"));
        } else if (participantOf(flow.vertexIndex()).equals(participantOf(target.vertexIndex()))) {
            findings.add(new ProfileFinding(flow.vertexIndex(), words(flow) + " reaches its own pool"));
        }
    }

    private void checkCondition(MutableList<ProfileFinding> findings, Condition condition) {
        Optional<ConditionKind> kind = condition.kind();
        if (kind.isEmpty()) {
            findings.add(new ProfileFinding(condition.vertexIndex(), words(condition) + " has no kind that this reader knows"));
            return;
        }
        switch (kind.get()) {
            case CHOSEN -> {
                Optional<BpmnElement> step = parent(condition.vertexIndex()).flatMap(flow -> parent(flow.vertexIndex()));
                if (!(step.orElse(null) instanceof Step chooser) || !isDoneByAPerson(chooser)) {
                    findings.add(new ProfileFinding(condition.vertexIndex(),
                            words(condition) + " asks what a person chose, and no person does the step"));
                }
            }
            case DONE_FEWER_TIMES -> {
                if (step(condition.countedElement()).isEmpty()) {
                    findings.add(new ProfileFinding(condition.vertexIndex(), words(condition) + " counts \""
                            + condition.countedElement() + "\", which is no step of the process"));
                }
                if (condition.countLimit().isEmpty() || condition.countLimit().getAsInt() < 1) {
                    findings.add(new ProfileFinding(condition.vertexIndex(), words(condition) + " has no limit of one or more"));
                }
            }
        }
    }

    private static boolean isDoneByAPerson(Step step) {
        return step.kind().filter(BpmnStepKind::doneByPerson).isPresent();
    }

    // ── Whether a kernel can direct from it ────────────────────────────────────

    /**
     * What keeps a kernel from directing work by this process, asked before a launch: every
     * finding of {@link #check()}, and what a process that people only read may lack.
     *
     * <ul>
     * <li>There is one start, and a step that is no end has a way out.</li>
     * <li>Where a step has more than one way, each has a condition or is the default way. A step's
     *     only way is always taken.</li>
     * <li>A gateway with more than one way has a default way.</li>
     * <li>A step that someone does has the topic of its request.</li>
     * <li>No loop passes only through gateways, since a kernel would not come to its end.</li>
     * <li>Every step is of a kind that a kernel directs: a start, a user task, an exclusive
     *     gateway or an end.</li>
     * </ul>
     *
     * @return the findings; empty when a kernel can direct from the process
     */
    public ImmutableList<ProfileFinding> checkDirects() {
        MutableList<ProfileFinding> findings = Lists.mutable.withAll(check());
        ImmutableList<Step> steps = steps();
        int starts = steps.count(step -> step.kind().filter(kind -> kind == BpmnStepKind.START).isPresent());
        if (starts != 1) {
            findings.add(ProfileFinding.ofTree("the process has " + starts + " starts, and a kernel begins at one"));
        }
        for (Step step : steps) {
            step.kind().ifPresent(kind -> checkDirects(findings, step, kind));
        }
        checkGatewayLoops(findings, steps);
        return findings.toImmutable();
    }

    private void checkDirects(MutableList<ProfileFinding> findings, Step step, BpmnStepKind kind) {
        switch (kind) {
            case START, USER_TASK, EXCLUSIVE, END -> { }
            default -> findings.add(new ProfileFinding(step.vertexIndex(),
                    words(step) + " is a " + kind.words()
                            + (step instanceof BpmnElement.Gateway ? " gateway" : "") + ", which a kernel does not direct yet"));
        }
        ImmutableList<SequenceFlow> ways = step.outgoing();
        if (kind == BpmnStepKind.END) {
            if (ways.notEmpty()) {
                findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " is an end and has a way out"));
            }
            return;
        }
        if (ways.isEmpty()) {
            findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " has no way out and is no end"));
        }
        if (ways.size() > 1) {
            for (SequenceFlow way : ways) {
                if (!way.otherwise() && way.condition().isEmpty()) {
                    findings.add(new ProfileFinding(way.vertexIndex(),
                            words(way) + " has no condition that a kernel can decide, and is not the default way"));
                }
            }
            if (step instanceof BpmnElement.Gateway && ways.noneSatisfy(SequenceFlow::otherwise)) {
                findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " has no default way"));
            }
        }
        if (kind.doneByPerson() && step.requestTopic().isEmpty()) {
            findings.add(new ProfileFinding(step.vertexIndex(), words(step) + " does not say the topic of its request"));
        }
    }

    /** Finds each gateway that leads back to itself with no other kind of step on the way. */
    private void checkGatewayLoops(MutableList<ProfileFinding> findings, ImmutableList<Step> steps) {
        Map<String, Set<String>> next = new LinkedHashMap<>();
        steps.select(BpmnElement.Gateway.class::isInstance).forEach(gateway -> next.put(gateway.identifier(), new HashSet<>()));
        next.forEach((identifier, reached) -> step(identifier).ifPresent(gateway ->
                gateway.outgoing().forEach(way -> {
                    if (next.containsKey(way.targetIdentifier())) {
                        reached.add(way.targetIdentifier());
                    }
                })));
        for (String identifier : next.keySet()) {
            if (reaches(next, identifier)) {
                step(identifier).ifPresent(gateway -> findings.add(new ProfileFinding(gateway.vertexIndex(),
                        words(gateway) + " is in a loop that passes only through gateways")));
            }
        }
    }

    /** Whether a gateway leads back to itself through gateways alone. */
    private static boolean reaches(Map<String, Set<String>> next, String identifier) {
        Set<String> seen = new HashSet<>();
        Deque<String> open = new ArrayDeque<>(next.get(identifier));
        while (!open.isEmpty()) {
            String here = open.pop();
            if (here.equals(identifier)) {
                return true;
            }
            if (seen.add(here)) {
                open.addAll(next.get(here));
            }
        }
        return false;
    }

    /** An element as a finding names it: what it is, and its identifier. */
    private String words(BpmnElement element) {
        String what = switch (element) {
            case Whole whole -> "The process";
            case Participant participant -> "The pool";
            case Lane lane -> "The lane";
            case Step step -> "The step";
            case SequenceFlow flow -> "The way";
            case MessageFlow flow -> "The message";
            case Condition condition -> "The condition of the way";
        };
        String identifier = element instanceof Condition
                ? parent(element.vertexIndex()).map(BpmnElement::identifier).orElse("") : element.identifier();
        return what + " \"" + identifier + "\"";
    }
}
