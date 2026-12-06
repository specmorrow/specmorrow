package com.specmorrow.openspec.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

/**
 * Closes every tool's input schema with {@code additionalProperties: false} (design D5, ADR sp-041), so a client that
 * sends an argument the tool does not define gets an error instead of the argument being silently ignored.
 */
@Component
class StrictToolSchemas implements BeanPostProcessor {
    @Override
    @SuppressWarnings("unchecked")
    public Object postProcessAfterInitialization(final Object bean, final String beanName) {
        if (!"toolSpecs".equals(beanName) || !(bean instanceof List<?> specs)) {
            return bean;
        }
        return ((List<SyncToolSpecification>) specs).stream().map(StrictToolSchemas::closed).toList();
    }

    private static SyncToolSpecification closed(final SyncToolSpecification spec) {
        final McpSchema.Tool tool = spec.tool();
        final Map<String, Object> schema = new LinkedHashMap<>(tool.inputSchema());
        schema.put("additionalProperties", false);
        return new SyncToolSpecification(
                new McpSchema.Tool(tool.name(), tool.title(), tool.description(), schema, tool.outputSchema(),
                        tool.annotations(), tool.meta(), tool.icons()),
                spec.callHandler());
    }
}
