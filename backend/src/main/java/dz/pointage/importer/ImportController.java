package dz.pointage.importer;

import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Excel data import, for the IT administrator (re-import is forced explicitly). */
@RestController
@RequestMapping("/api/import")
@PreAuthorize("hasRole('IT_ADMIN')")
public class ImportController {
    private final ExcelImportService importer;

    public ImportController(ExcelImportService importer) {
        this.importer = importer;
    }

    @PostMapping
    public ExcelImportService.ImportResult upload(@RequestParam("file") MultipartFile file,
                                                  @RequestParam(defaultValue = "false") boolean force) throws IOException {
        if (file.isEmpty()) throw ApiException.badRequest("EMPTY_FILE", "Choose an Excel file");
        String name = file.getOriginalFilename() == null ? "workbook.xlsx" : file.getOriginalFilename();
        if (!name.toLowerCase().endsWith(".xlsx")) throw ApiException.badRequest("BAD_FILE_TYPE", "Only .xlsx workbooks are accepted");
        return importer.importWorkbook(file.getBytes(), name, force);
    }

    @GetMapping("/batches")
    public List<ExcelImportService.BatchView> batches() {
        return importer.batches();
    }

    @GetMapping("/batches/{id}")
    public ExcelImportService.BatchView batch(@PathVariable long id) {
        return importer.batch(id);
    }

    @GetMapping("/batches/{id}/issues")
    public PageResponse<ExcelImportService.Issue> issues(@PathVariable long id, @RequestParam(required = false) String severity,
                                                         @RequestParam(required = false) String sheet,
                                                         @RequestParam(required = false) Integer page,
                                                         @RequestParam(required = false) Integer size) {
        return importer.issues(id, severity, sheet, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }
}
