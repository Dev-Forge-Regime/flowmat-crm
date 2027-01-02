package org.myweb.flowmat.crm.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.api.dto.request.ContactMergeRequest;
import org.myweb.flowmat.crm.api.dto.response.ContactMergeResponse;
import org.myweb.flowmat.crm.api.dto.response.ContactMergeResponse.Details;
import org.myweb.flowmat.crm.api.dto.response.ContactMergeResponse.Moved;
import org.myweb.flowmat.crm.api.dto.response.CrmContactResponse;
import org.myweb.flowmat.crm.domain.entity.CrmContact;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.CreateRequests;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.repository.CrmContactRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Makes one contact of two that are the same person (V7). The activities of the merged one move to the kept one; deals point at no contact,
 * so none moves. There is no undoing it, but everything needed to put it right by hand is kept.
 */
@Service
@RequiredArgsConstructor
public class ContactMergeService {

    private record Field(String name, Function<CrmContact, String> get, BiConsumer<CrmContact, String> set) {
    }

    private static final List<Field> FIELDS = List.of(new Field("contactName", CrmContact::getContactName, CrmContact::setContactName),
        new Field("jobTitle", CrmContact::getJobTitle, CrmContact::setJobTitle), new Field("phone", CrmContact::getPhone, CrmContact::setPhone),
        new Field("email", CrmContact::getEmail, CrmContact::setEmail), new Field("note", CrmContact::getNote, CrmContact::setNote));

    private final CrmService crm;
    private final CrmContactRepository contacts;
    private final ContactMerges merges;
    private final CreateRequests requests;
    private final ProjectAccess access;
    private final CurrentUser user;
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public CrmContactResponse merge(ContactMergeRequest request) {
        if (request == null) {
            throw Fields.bad("Send the two contacts.");
        }
        String keptId = Fields.required(request.keptId(), "keptId");
        String mergedId = Fields.required(request.mergedId(), "mergedId");
        String project = contacts.findById(keptId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND)).getProjectId();
        access.requireProjectWriteAccess(project);
        if (keptId.equals(mergedId)) {
            throw Fields.bad("Choose two different contacts.");
        }
        String userId = user.requireId();
        crm.partnerNames(project);
        requests.once(project, request.requestId(), "merge", request, () -> {
            // Locked in the order of their ids, so that the same two merged both ways at once do not deadlock.
            Stream.of(keptId, mergedId).sorted().forEach(contacts::findForUpdate);
            CrmContact kept = locked(keptId, project);
            CrmContact merged = locked(mergedId, project);
            if (!kept.getPartnerId().equals(merged.getPartnerId())) {
                throw Fields.bad("Both contacts must be at the same partner.");
            }
            merges.requireNotMerged(keptId);
            merges.requireNotMerged(mergedId);
            if (merges.hasTakenIn(mergedId)) {
                throw new BusinessException(ErrorCode.CONFLICT, merged.getContactName() + " has another contact merged into it; keep that one instead.");
            }
            requireVersion(kept, request.keptVersion());
            requireVersion(merged, request.mergedVersion());
            String keptBefore = json(details(kept));
            String mergedBefore = json(details(merged));
            OffsetDateTime now = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
            for (Field field : FIELDS) {
                field.set().accept(kept, chosen(field, kept, merged, request.choices()));
            }
            kept.setActive(kept.isActive() || merged.isActive());
            merged.setActive(false);
            for (CrmContact one : List.of(kept, merged)) {
                one.setVersion(one.getVersion() + 1);
                one.setUpdatedBy(userId);
                one.setUpdatedAt(now);
            }
            contacts.saveAllAndFlush(List.of(kept, merged));
            List<String> moved = jdbc.sql("update crm_activity set contact_id = :kept where contact_id = :merged returning activity_id")
                .param("kept", keptId).param("merged", mergedId).query(String.class).list();
            jdbc.sql("""
                    insert into crm_contact_merge (merged_id, kept_id, project_id, merged_before, kept_before, activity_ids, merged_by, merged_at)
                    values (:merged, :kept, :project, cast(:mergedBefore as jsonb), cast(:keptBefore as jsonb), cast(:moved as varchar[]), :by, :at)
                    """)
                .param("merged", mergedId).param("kept", keptId).param("project", project).param("mergedBefore", mergedBefore)
                .param("keptBefore", keptBefore).param("moved", moved.toArray(String[]::new)).param("by", userId).param("at", now).update();
            return keptId;
        });
        return crm.contact(keptId);
    }

    /** The merges into this contact, newest first. */
    public List<ContactMergeResponse> mergesInto(String contactId) {
        CrmContact kept = contacts.findById(contactId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectReadAccess(kept.getProjectId());
        List<ContactMergeResponse> found = new ArrayList<>();
        jdbc.sql("select * from crm_contact_merge where kept_id = :kept order by merged_at desc, merged_id").param("kept", contactId).query((row, at) ->
            new ContactMergeResponse(row.getString("merged_id"), details(row.getString("merged_before")), details(row.getString("kept_before")), List.of(),
                row.getString("merged_by"), row.getObject("merged_at", OffsetDateTime.class))).list().forEach(one -> found.add(new ContactMergeResponse(
                    one.mergedId(), one.merged(), one.kept(), moved(one.mergedId()), one.mergedBy(), one.mergedAt())));
        return found;
    }

    private List<Moved> moved(String mergedId) {
        return jdbc.sql("""
                select a.activity_id, a.happened_on, a.summary from crm_contact_merge m join crm_activity a on a.activity_id = any(m.activity_ids)
                where m.merged_id = :merged order by a.happened_on desc, a.activity_id
                """).param("merged", mergedId)
            .query((row, at) -> new Moved(row.getString("activity_id"), row.getObject("happened_on", LocalDate.class), row.getString("summary"))).list();
    }

    private CrmContact locked(String contactId, String project) {
        return contacts.findById(contactId).filter(one -> one.getProjectId().equals(project))
            .orElseThrow(() -> Fields.bad("Choose two contacts of this project."));
    }

    private static void requireVersion(CrmContact contact, Long expected) {
        if (expected == null || expected != contact.getVersion()) {
            throw new BusinessException(ErrorCode.CONFLICT, "The contact changed since it was opened; reload it and try again.");
        }
    }

    /** What the kept contact will have: what the two share, what only one has, or what the person chose. */
    private static String chosen(Field field, CrmContact kept, CrmContact merged, Map<String, String> choices) {
        String mine = field.get().apply(kept);
        String other = field.get().apply(merged);
        if (other == null || other.equals(mine)) {
            return mine;
        }
        if (mine == null) {
            return other;
        }
        String choice = choices == null ? null : choices.get(field.name());
        if ("kept".equals(choice)) {
            return mine;
        }
        if ("merged".equals(choice)) {
            return other;
        }
        throw Fields.bad("Both contacts have " + field.name() + "; say which to keep.");
    }

    private static Details details(CrmContact one) {
        return new Details(one.getContactName(), one.getJobTitle(), one.getPhone(), one.getEmail(), one.getNote(), one.isActive());
    }

    private Details details(String json) {
        try {
            return mapper.readValue(json, Details.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String json(Details details) {
        try {
            return mapper.writeValueAsString(details);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
