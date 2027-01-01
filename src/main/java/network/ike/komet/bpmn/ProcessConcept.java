package network.ike.komet.bpmn;

import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.terms.ConceptEnumerationFacade;
import dev.ikm.tinkar.terms.EntityProxy;

import java.util.UUID;

/**
 * The Process bindings, generated apart and committed where they are used, of the knowledge set {@code d890e06f-ec35-429a-b541-d0ead19695e2} — DO NOT EDIT.
 * A component's identity is {@code T5(setUuid, fullyQualifiedNameAtBirth)} unless the ledger
 * adopted an established one; regenerate from the ledger.
 */
public enum ProcessConcept implements ConceptEnumerationFacade<ProcessConcept> {

    /**
     * A process as one tree, in the terms of the Business Process Model and Notation: the elements of a process, their kinds, the keys of the properties an element has, the conditions a kernel reads, and the patterns of a process and of its drawing.
     */
    PROCESS_MODEL("BPMN process model (IkeFoundation)", "f4f433d7-c478-55a8-bef5-9ea731d9dfdf"),

    /**
     * A vertex of a process: the process itself, a party, a step or a flow.
     */
    ELEMENT("BPMN element (IkeFoundation)", "4bbd3f26-0eac-5362-8c38-f5dac36bdc08"),

    /**
     * The whole of one piece of work, from its start to its ends. The root of the tree.
     */
    PROCESS("BPMN process (IkeFoundation)", "18b0bd4c-d5a2-5240-99cf-f8a89da7f2a2"),

    /**
     * A party that takes part in a process, drawn as a pool. It contains its lanes, or its steps where it has no lanes, and the message flows that leave it.
     */
    PARTICIPANT("BPMN participant (IkeFoundation)", "c25afe32-8e01-5760-94df-6f2baf816b17"),

    /**
     * A division of a pool, which says who within the party does a step. It contains steps.
     */
    LANE("BPMN lane (IkeFoundation)", "ddda3f27-4bf1-5049-9d99-f339b8f6b828"),

    /**
     * A step in which work is done.
     */
    ACTIVITY("BPMN activity (IkeFoundation)", "f5102e9d-1cbf-5211-94dd-8c83f688e360"),

    /**
     * Something that happens in a process: it starts, a message arrives or is sent, it ends.
     */
    EVENT("BPMN event (IkeFoundation)", "530047ad-929b-5c52-9268-a7a2427b8d73"),

    /**
     * A point in a process where the way divides or joins, and no work is done.
     */
    GATEWAY("BPMN gateway (IkeFoundation)", "82f83523-7ae4-59de-86a2-23f398d67841"),

    /**
     * The way from one step to the next within a pool. It is under the step it leaves, and names the step it reaches.
     */
    SEQUENCE_FLOW("BPMN sequence flow (IkeFoundation)", "4f1e7ad8-c85a-5f4e-8e46-d1aaa39355e1"),

    /**
     * What one party sends to another. It is under the step or the party it leaves, and names the step or the party it reaches.
     */
    MESSAGE_FLOW("BPMN message flow (IkeFoundation)", "c466c887-c1cd-5161-b1d9-64dd12f4a103"),

    /**
     * An activity that is one piece of work and is not divided further in the process.
     */
    TASK("BPMN task (IkeFoundation)", "d20b91e0-be15-57f3-bfe5-5fdb3c8b11ee"),

    /**
     * A task that a person does.
     */
    USER_TASK("BPMN user task (IkeFoundation)", "dd7f5639-d9db-5ca4-ad84-a29ebe5c415d"),

    /**
     * A task that sends a message.
     */
    SEND_TASK("BPMN send task (IkeFoundation)", "f761f388-acc4-53bf-8e73-d97735acd53e"),

    /**
     * A task that waits for a message.
     */
    RECEIVE_TASK("BPMN receive task (IkeFoundation)", "6f14a012-e546-5541-890b-72b7ed5a0abb"),

    /**
     * A task that is decided by rules.
     */
    BUSINESS_RULE_TASK("BPMN business rule task (IkeFoundation)", "6000e26a-cb37-5eb5-9033-70e35cb75b70"),

    /**
     * An activity that is a process of its own and is drawn closed. Where that process has a diagram, the activity refers to it.
     */
    COLLAPSED_SUB_PROCESS("BPMN collapsed sub-process (IkeFoundation)", "2d6ceb3c-ed47-5efa-ae09-392200af5a0c"),

    /**
     * The event that begins a process.
     */
    START_EVENT("BPMN start event (IkeFoundation)", "cbdec6e8-40b1-5315-a199-510118dbf44b"),

    /**
     * An event between the start of a process and its end.
     */
    INTERMEDIATE_EVENT("BPMN intermediate event (IkeFoundation)", "04d95bd5-4ccc-5fcc-810e-4e4a1b72a3fe"),

    /**
     * An intermediate event that waits for its trigger, such as a message that arrives.
     */
    INTERMEDIATE_CATCH_EVENT("BPMN intermediate catch event (IkeFoundation)", "2bcaf872-bc44-5d73-9a7b-2c70ba85cec1"),

    /**
     * An intermediate event that produces its trigger, such as a message that is sent.
     */
    INTERMEDIATE_THROW_EVENT("BPMN intermediate throw event (IkeFoundation)", "1d629d64-1b29-5aaf-92d3-37831e14e58d"),

    /**
     * An event that ends a process.
     */
    END_EVENT("BPMN end event (IkeFoundation)", "68ae5a57-38fe-54a7-b9fc-a85e6f8766fb"),

    /**
     * A gateway from which exactly one way is taken.
     */
    EXCLUSIVE_GATEWAY("BPMN exclusive gateway (IkeFoundation)", "35cdd7e0-1105-51e2-a020-4f242c8e92fb"),

    /**
     * A gateway from which every way is taken.
     */
    PARALLEL_GATEWAY("BPMN parallel gateway (IkeFoundation)", "fcbee149-f84b-5fe3-b37f-2c74cd7debb8"),

    /**
     * What an event waits for or produces: the value of the event trigger key.
     */
    EVENT_TRIGGER_KIND("BPMN event trigger kind (IkeFoundation)", "66906afd-ce36-578d-976a-5a78a362501c"),

    /**
     * An event trigger: a message that arrives, for an event that waits, or a message that is sent, for an event that produces it.
     */
    MESSAGE("BPMN message (IkeFoundation)", "99365848-645d-5841-8005-5732ac0880ac"),

    /**
     * A condition that a kernel can decide: the meaning of a vertex under a flow, which says when that way is taken. Its kind says how it is decided. The words that a person reads are the flow's own, and a kernel never reads them.
     */
    FLOW_CONDITION("Flow condition (IkeFoundation)", "b72f0fe1-c87a-590b-be6d-954924fef058"),

    /**
     * A flow condition that holds when the person who did the step chose this flow.
     */
    PERSON_CHOSE_THIS_WAY("Person chose this way (IkeFoundation)", "46386671-d2fa-5167-997b-73496a493d47"),

    /**
     * A flow condition that holds while a named step has been done fewer times than a stated number, counted from the execution records. The counted element names the step, and the count limit is the number.
     */
    STEP_WAS_DONE_FEWER_TIMES_THAN("Step was done fewer times than (IkeFoundation)", "f5df17f5-50b2-5618-8561-d621e6324fad"),

    /**
     * A key of a property that an element of a process has.
     */
    PROPERTY("BPMN property (IkeFoundation)", "a11e8b4c-3ad7-57de-a39b-e06f6fb0a9fc"),

    /**
     * The short name by which the text of a process, a BPMN file, a flow and an execution record name an element. It tells an element apart from its siblings. A text. BPMN calls it the id.
     */
    ELEMENT_IDENTIFIER("BPMN element identifier (IkeFoundation)", "4578c24c-8b52-57f6-9525-e28b600d4208"),

    /**
     * The words drawn on an element. A flow has them too, as the word of that way. A text.
     */
    ELEMENT_NAME("BPMN element name (IkeFoundation)", "e198bd39-e69b-5370-82c1-2de629a03069"),

    /**
     * Which kind of activity, event, gateway or flow condition a vertex is. A property, so that an element can change its kind and stay the same element. A concept.
     */
    ELEMENT_KIND("BPMN element kind (IkeFoundation)", "b7732c53-a616-5f51-8044-9ba6bb25893a"),

    /**
     * What an event waits for or produces. A concept. BPMN calls it the event definition.
     */
    EVENT_TRIGGER("BPMN event trigger (IkeFoundation)", "4eb64a26-1bdc-5515-96ca-1cda81f36545"),

    /**
     * The element that a flow reaches, by its element identifier. A text. BPMN calls it the target reference.
     */
    FLOW_TARGET("BPMN flow target (IkeFoundation)", "622f9d14-a0b2-5a6a-b80a-4ccda5ccd00e"),

    /**
     * Marks the way that is taken from a step when the condition of no other way holds. True or false.
     */
    DEFAULT_FLOW("BPMN default flow (IkeFoundation)", "1793fdb8-2b29-54c8-b00d-dc6c57e5a262"),

    /**
     * Marks the one pool that a process is told from. True or false.
     */
    MAIN_PARTICIPANT("BPMN main participant (IkeFoundation)", "b44718c4-9ede-51fc-995d-356c5db2880d"),

    /**
     * The process that a participant or a collapsed sub-process stands for, where that process has a diagram of its own. A concept.
     */
    REFERS_TO_PROCESS("BPMN refers to process (IkeFoundation)", "f70bfde6-901d-5ba0-8dc8-4f486ffe8dae"),

    /**
     * The concept that a step or a party is, where it has one. A concept.
     */
    CONCEPT_BINDING("BPMN concept binding (IkeFoundation)", "87f9eaf2-19fa-564d-a4f9-9755e02318b3"),

    /**
     * The topic of the request that a step asks, on a step that someone does. The services that may act are found by it, so it says who may act as a kind of work and never as a person or a key. A concept.
     */
    REQUEST_TOPIC("Request topic (IkeFoundation)", "49d8ec8d-8030-5f68-9e17-60dce7d98ea9"),

    /**
     * The step that a flow condition counts, by its element identifier. A text.
     */
    COUNTED_ELEMENT("Counted element (IkeFoundation)", "ce145160-02de-576b-8e05-a0d5e0fc5d18"),

    /**
     * The number that the count of a step is compared with. A whole number.
     */
    COUNT_LIMIT("Count limit (IkeFoundation)", "7152cf2c-f057-5e5b-91a8-c2107085c009"),

    /**
     * Where the elements of a process are drawn: the meaning of the diagram layout pattern, and the root of its tree.
     */
    DIAGRAM_LAYOUT("BPMN diagram layout (IkeFoundation)", "c9483d4d-5a20-51fa-8844-bcd62c32cd5d"),

    /**
     * Where one element of a process is drawn, named by its element identifier: a vertex under the diagram layout.
     */
    PLACED_ELEMENT("BPMN placed element (IkeFoundation)", "e15c984a-29bd-5ace-b906-783f88e1011b"),

    /**
     * The rectangle that an element is drawn in: its left, its top, its width and its height, in points. A list of four numbers.
     */
    BOUNDS("BPMN bounds (IkeFoundation)", "8f12dbe1-4e44-5b49-983b-2c785c4eaab5"),

    /**
     * The rectangle that an element's words are drawn in, where they stand apart from its shape: left, top, width and height, in points. A list of four numbers.
     */
    LABEL_BOUNDS("BPMN label bounds (IkeFoundation)", "bffa7cdf-9801-5468-90fd-4ca1527f1e42"),

    /**
     * The points of a flow's line, from the element it leaves to the element it reaches, each as two numbers, across and down, in points. A list of numbers in pairs.
     */
    PATH("BPMN path (IkeFoundation)", "450ffdd9-270a-5b44-949a-44bb166de9c0"),

    /**
     * What a process is, as a tree of its elements: the meaning of the process definition pattern.
     */
    PROCESS_DEFINITION("BPMN process definition (IkeFoundation)", "ff1bc0d9-1ce6-5d5c-8e55-fd4bc1af35c5"),

    /**
     * Stating a process so that a person can read it and a kernel can direct it: the purpose of the process definition pattern and its field.
     */
    PROCESS_STRUCTURE("BPMN process structure (IkeFoundation)", "119419cd-52d4-5081-b2a3-9ccf16689f3b"),

    /**
     * The tree that is the process: the field of the process definition pattern.
     */
    PROCESS_CONTENT("BPMN process content (IkeFoundation)", "0b830b66-9c2d-5cc4-b2a4-d894e4ad1bdf"),

    /**
     * Drawing a process as its authors placed it: the purpose of the diagram layout pattern and its field.
     */
    LAYOUT_STRUCTURE("BPMN layout structure (IkeFoundation)", "74290ac4-acf9-5798-9c24-f15da635f5af"),

    /**
     * The tree that is the drawing: the field of the diagram layout pattern.
     */
    LAYOUT_CONTENT("BPMN layout content (IkeFoundation)", "1c65b44a-010e-5ac2-86f7-89a75f338560");

    private final EntityProxy.Concept proxy;

    ProcessConcept(String fullyQualifiedName, String uuids) {
        this.proxy = EntityProxy.Concept.make(fullyQualifiedName, uuids(uuids));
    }

    @Override
    public EntityProxy.Concept conceptForEnum() {
        return proxy;
    }

    @Override
    public PublicId publicId() {
        return proxy.publicId();
    }

    /**
     * @return the nid, resolved once and cached, as the proxy does
     */
    @Override
    public long nid() {
        return proxy.nid();
    }

    /**
     * @return the fully qualified name at birth, with no store lookup
     */
    @Override
    public String description() {
        return proxy.description();
    }

    /**
     * @return the proxy's text, so logs and debugging read as they did before enums
     */
    @Override
    public String toString() {
        return proxy.toString();
    }

    private static UUID[] uuids(String text) {
        String[] parts = text.split(",");
        UUID[] uuids = new UUID[parts.length];
        for (int i = 0; i < parts.length; i++) {
            uuids[i] = UUID.fromString(parts[i]);
        }
        return uuids;
    }
}
