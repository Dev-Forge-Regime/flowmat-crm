package org.myweb.flowmat.crm.global;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Makes a record once for each request id of a project, however often the request comes (V6). */
@Component
@RequiredArgsConstructor
public class CreateRequests {
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;

    private record Made(String kind, String content, String id) {
    }

    /**
     * In one transaction, makes the record and keeps which request it was for; or, when that request made one already, makes nothing.
     * Refuses with 409 when the id came before with something else. Without an id it always makes one, as callers that send none expect.
     *
     * @param request the request as sent; its {@code requestId} is left out of the comparison
     * @param make    saves the record and answers its id
     * @return the id of the record, made now or before
     */
    public String once(String projectId, String requestId, String kind, Object request, Supplier<String> make) {
        String id = Fields.text(requestId, "requestId", 100);
        if (id == null) {
            return transaction.execute(status -> make.get());
        }
        String content = digest(request);
        return transaction.execute(status -> {
            // The same request twice at the same moment: the second waits here, and then finds the first.
            jdbc.sql("select 1 from pg_advisory_xact_lock(hashtext(:key))").param("key", "request|" + projectId + "|" + id).query().singleRow();
            Optional<Made> before = jdbc.sql("select kind, content, made_id as id from create_request where project_id = :project and request_id = :id")
                .param("project", projectId).param("id", id).query(Made.class).optional();
            if (before.isPresent()) {
                if (!before.get().kind().equals(kind) || !before.get().content().equals(content)) {
                    throw new BusinessException(ErrorCode.CONFLICT, "This request was saved before with other content.");
                }
                return before.get().id();
            }
            String made = make.get();
            jdbc.sql("insert into create_request (project_id, request_id, kind, content, made_id) values (:project, :id, :kind, :content, :made)")
                .param("project", projectId).param("id", id).param("kind", kind).param("content", content).param("made", made).update();
            return made;
        });
    }

    private String digest(Object request) {
        ObjectNode content = mapper.valueToTree(request);
        content.remove("requestId");
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(mapper.writeValueAsString(content).getBytes(StandardCharsets.UTF_8)));
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
