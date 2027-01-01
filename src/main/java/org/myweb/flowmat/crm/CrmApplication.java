package org.myweb.flowmat.crm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** FlowMat's CRM-lite as a service of its own (docs/adr/ADR-001-extract-crm-from-flowmat.md). */
@SpringBootApplication
public class CrmApplication {
    public static void main(String[] args) {
        SpringApplication.run(CrmApplication.class, args);
    }
}
