package com.equilytics.smartapi;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class ScripMasterReader {
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    public List<ScripEntry> readNseEquities(Path file) {
        try (var in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Snapshot exceeds size limit");
            List<ScripEntry> all = objectMapper.readValue(bytes, new TypeReference<List<ScripEntry>>() {});
            if (all == null) throw new IllegalArgumentException("Missing snapshot entries");
            List<ScripEntry> entries = all.stream().filter(Objects::nonNull).filter(this::isNseEquity).toList();
            if (entries.size() < 1000) throw new IllegalArgumentException("Snapshot coverage too low");
            ScripIdentityValidator.validate(entries);
            return entries;
        } catch (IOException | JacksonException e) {
            throw new IllegalArgumentException("Could not read instrument snapshot");
        }
    }

    private boolean isNseEquity(ScripEntry e) {
        return "NSE".equals(e.exchSeg()) && (e.instrumenttype() == null || e.instrumenttype().isEmpty())
                && e.symbol() != null && e.symbol().endsWith("-EQ");
    }
}
