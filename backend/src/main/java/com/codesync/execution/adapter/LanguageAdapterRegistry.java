package com.codesync.execution.adapter;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring registry mapping language IDs to their LanguageAdapter implementations.
 */
@Component
public class LanguageAdapterRegistry {

    private final Map<String, LanguageAdapter> adapters = new LinkedHashMap<>();

    public LanguageAdapterRegistry(List<LanguageAdapter> adapterBeans) {
        for (LanguageAdapter adapter : adapterBeans) {
            adapters.put(adapter.getLanguageId(), adapter);
        }
    }

    public LanguageAdapter getRequiredAdapter(String languageId) {
        LanguageAdapter adapter = adapters.get(languageId);
        if (adapter == null) {
            throw new IllegalArgumentException("No execution adapter registered for language: " + languageId);
        }
        return adapter;
    }
}
