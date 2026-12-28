package com.equilytics.instrument.controller;

import com.equilytics.instrument.StockImporter;
import com.equilytics.smartapi.ScripEntry;
import com.equilytics.smartapi.ScripMasterReader;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/instruments")
public class InstrumentController {

    private final StockImporter stockImporter;
    private final ScripMasterReader scripMasterReader;
    private final Path scripMasterPath;

    public InstrumentController(
            StockImporter stockImporter,
            ScripMasterReader scripMasterReader,
            @Value("${equilytics.instrument.scrip-master-path}")
            String scripMasterPath) {

        this.stockImporter = stockImporter;
        this.scripMasterReader = scripMasterReader;
        this.scripMasterPath = Path.of(scripMasterPath);
    }

    @PostMapping("/import")
    public synchronized ImportResponse importStocks() {

        if (!Files.isRegularFile(scripMasterPath)
                || !Files.isReadable(scripMasterPath)) {

            throw new IllegalStateException(
                    "Scrip master file is unavailable");
        }

        List<ScripEntry> entries =
                scripMasterReader.readNseEquities(scripMasterPath);

        StockImporter.ImportResult result =
                stockImporter.importStocks(entries);

        return new ImportResponse(
                entries.size(),
                result.created(),
                result.updated(),
                result.skipped(),
                result.failed()
        );
    }

    public record ImportResponse(
            int total,
            int created,
            int updated,
            int skipped,
            int failed
    ) {
    }
}