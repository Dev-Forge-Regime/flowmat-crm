package org.myweb.flowmat.crm.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.api.dto.request.ContactImportRequest;
import org.myweb.flowmat.crm.api.dto.request.CrmContactRequest;
import org.myweb.flowmat.crm.domain.entity.CrmContact;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.global.ImportResponse;
import org.myweb.flowmat.crm.global.ImportResponse.Row;
import org.myweb.flowmat.crm.global.ImportResponse.Status;
import org.myweb.flowmat.crm.repository.CrmContactRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Many contacts at once, all or none (docs/benchmark.md, build order 7). */
@Service
@RequiredArgsConstructor
public class ContactImportService {
    private final CrmContactRepository contacts;
    private final CrmService crm;
    private final PartnerQuery partners;
    private final ProjectAccess access;
    private final CurrentUser user;
    private final TransactionTemplate transaction;

    public ImportResponse importRows(ContactImportRequest request) {
        if (request == null) {
            throw Fields.bad("Send the contacts.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        ImportResponse.requireRows(request.rows());
        String userId = user.requireId();
        Map<String, PartnerView> byName = new HashMap<>();
        partners.list(project).stream().filter(PartnerView::active).forEach(one -> byName.put(key(one.partnerName()), one));

        return transaction.execute(status -> {
            // Two imports of one file at once would both find its rows new.
            contacts.lockKey("crm_contact|" + project);
            List<CrmContact> known = new ArrayList<>(contacts.findAllByProjectId(project));
            List<CrmContact> made = new ArrayList<>();
            List<Row> rows = new ArrayList<>();
            for (int at = 0; at < request.rows().size(); at++) {
                try {
                    CrmContact contact = contact(project, byName, request.rows().get(at), userId);
                    boolean same = known.stream().anyMatch(one -> same(one, contact));
                    rows.add(Row.of(at, same ? Status.SAME : Status.NEW, null));
                    if (!same) {
                        known.add(contact);
                        made.add(contact);
                    }
                } catch (BusinessException e) {
                    rows.add(Row.of(at, Status.PROBLEM, e.getMessage()));
                }
            }
            ImportResponse result = ImportResponse.of(request.dryRun(), rows);
            if (result.saved()) {
                made.stream().map(CrmContact::getPartnerId).distinct().sorted().forEach(partners::hold);
                contacts.saveAllAndFlush(made);
            }
            return result;
        });
    }

    private CrmContact contact(String project, Map<String, PartnerView> byName, ContactImportRequest.Row row, String userId) {
        if (row == null) {
            throw Fields.bad("The row is empty.");
        }
        String partnerName = Fields.required(row.partnerName(), "partnerName");
        PartnerView partner = byName.get(key(partnerName));
        if (partner == null) {
            throw Fields.bad("No partner in use is called " + partnerName + ".");
        }
        return crm.newContact(project, partner, new CrmContactRequest(project, partner.partnerId(), row.contactName(), row.jobTitle(),
            row.phone(), row.email(), row.note(), null, null, null), userId);
    }

    /** One person at one partner: the same name, and the same phone or e-mail, or neither in the file. */
    private static boolean same(CrmContact known, CrmContact row) {
        if (!known.getPartnerId().equals(row.getPartnerId()) || !key(known.getContactName()).equals(key(row.getContactName()))) {
            return false;
        }
        boolean phone = row.getPhone() != null && known.getPhone() != null
            && row.getPhone().replaceAll("\\D", "").equals(known.getPhone().replaceAll("\\D", ""));
        boolean email = row.getEmail() != null && row.getEmail().equalsIgnoreCase(known.getEmail());
        return phone || email || row.getPhone() == null && row.getEmail() == null;
    }

    private static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
