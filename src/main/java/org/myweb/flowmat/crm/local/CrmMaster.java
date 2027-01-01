package org.myweb.flowmat.crm.local;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Where customers come from (docs/adr/ADR-003-standalone.md): {@code erp}, whose partners, items and quotes are pointed at by id, or
 * {@code local}, this service's own short customer records. One for the whole service, set by {@code crm.master}.
 */
@Component
public class CrmMaster {
    public static final String ERP = "erp";
    public static final String LOCAL = "local";

    private final String name;

    public CrmMaster(@Value("${crm.master:erp}") String name) {
        this.name = name.trim().toLowerCase(Locale.ROOT);
        if (!this.name.equals(ERP) && !this.name.equals(LOCAL)) {
            throw new IllegalArgumentException("crm.master (CRM_MASTER) is erp or local, not " + name + ".");
        }
    }

    public String name() {
        return name;
    }

    public boolean local() {
        return name.equals(LOCAL);
    }
}
