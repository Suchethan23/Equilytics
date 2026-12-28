package com.equilytics.smartapi;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Component;


@Component
public class ScripMasterReader {

    private final ObjectMapper objectMapper = new ObjectMapper();

    // Reads the whole file and keeps only NSE equities (the "-EQ" series).
    public List<ScripEntry> readNseEquities(Path file) {
        try {
            List<ScripEntry> all = objectMapper.readValue(
                    file.toFile(), new TypeReference<List<ScripEntry>>() {});

            return all.stream()
                    .filter(this::isNseEquity)
                    .toList();
        } catch (JacksonException e) {
            throw new IllegalStateException("Could not read scrip master: " + file, e);
        }
    }

    private boolean isNseEquity(ScripEntry e) {
        return "NSE".equals(e.exchSeg())
                && (e.instrumenttype() == null || e.instrumenttype().isEmpty())
                && e.symbol() != null
                && e.symbol().endsWith("-EQ");
    }
}