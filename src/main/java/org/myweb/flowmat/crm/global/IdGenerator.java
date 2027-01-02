package org.myweb.flowmat.crm.global;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** New row ids, in FlowMat's form, so rows copied from FlowMat and rows made here look alike. */
@Component
public class IdGenerator {

    public String generate() {
        return UUID.randomUUID().toString();
    }
}
