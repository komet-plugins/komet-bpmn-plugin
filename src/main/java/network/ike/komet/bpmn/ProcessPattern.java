package network.ike.komet.bpmn;

import dev.ikm.tinkar.common.id.PublicId;
import dev.ikm.tinkar.terms.PatternEnumerationFacade;
import dev.ikm.tinkar.terms.EntityProxy;

import java.util.UUID;

/**
 * The Process bindings, generated apart and committed where they are used, of the knowledge set {@code d890e06f-ec35-429a-b541-d0ead19695e2} — DO NOT EDIT.
 * A component's identity is {@code T5(setUuid, fullyQualifiedNameAtBirth)} unless the ledger
 * adopted an established one; regenerate from the ledger.
 */
public enum ProcessPattern implements PatternEnumerationFacade<ProcessPattern> {

    /**
     * One process, as one tree about the process concept: its root is the process, its edges are containment, and a flow names the element it reaches. Its vertex identities persist across versions, so a renamed or a moved step is the same step.
     */
    PROCESS_DEFINITION_PATTERN("BPMN process definition pattern (IkeFoundation)", "345dce07-b1e2-5c09-9a40-ec6077c76af8"),

    /**
     * The drawing of one process, as one tree about the same process concept: a vertex for each placed element, named by its element identifier.
     */
    DIAGRAM_LAYOUT_PATTERN("BPMN diagram layout pattern (IkeFoundation)", "f8b02549-0fb0-5449-a84c-89e4efe8ed87");

    private final EntityProxy.Pattern proxy;

    ProcessPattern(String fullyQualifiedName, String uuids) {
        this.proxy = EntityProxy.Pattern.make(fullyQualifiedName, uuids(uuids));
    }

    @Override
    public EntityProxy.Pattern patternForEnum() {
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
