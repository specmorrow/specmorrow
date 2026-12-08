package com.specmorrow.openspec.repository;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Full-text search over the generated {@code search} column, which JPA does not map (design D4). */
@Repository
@RequiredArgsConstructor
public class SpecRequirementSearchRepository {
    private final JdbcClient jdbc;

    public record Hit(long id, String capabilityPath, String requirementId, String title, String body) { }

    /** An exact requirement ID ranks first, then text relevance, then document order. */
    public List<Hit> search(final long snapshotId, final String query, final String capabilityPrefix, final int limit) {
        final String prefix = capabilityPrefix == null ? "" : capabilityPrefix;
        final String prefixFilter = prefix.isBlank()
                ? ""
                : " and r.capability_path like :prefix escape '\\'";
        final String sql = "select r.id, r.capability_path, r.requirement_id, r.title, r.body from spec_requirement r"
                + " where r.snapshot_id = :snapshot" + prefixFilter
                + " and (r.requirement_id = :query or r.search @@ websearch_to_tsquery('english', :query))"
                + " order by (r.requirement_id = :query) desc,"
                + " ts_rank_cd(r.search, websearch_to_tsquery('english', :query)) desc,"
                + " r.capability_path, r.ordinal limit :limit";
        JdbcClient.StatementSpec statement = jdbc.sql(sql)
                .param("snapshot", snapshotId)
                .param("query", query.strip())
                .param("limit", limit);
        if (!prefixFilter.isEmpty()) {
            statement = statement.param("prefix", escapeLike(prefix) + "%");
        }
        return statement
                .query((rs, row) -> new Hit(rs.getLong("id"), rs.getString("capability_path"),
                        rs.getString("requirement_id"), rs.getString("title"), rs.getString("body")))
                .list();
    }

    private static String escapeLike(final String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
