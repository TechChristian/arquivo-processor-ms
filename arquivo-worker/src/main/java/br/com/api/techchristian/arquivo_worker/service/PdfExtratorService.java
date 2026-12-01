package br.com.api.techchristian.arquivo_worker.service;

import br.com.api.techchristian.arquivo_worker.exception.PdfProcessamentoException;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
@Slf4j
public class ArquivoWorkerService {

    public String extrairTexto(String caminho) {

        //transforma o texto do caminho em path.
        Path arquivo = Path.of(caminho);

        if (!Files.exists(arquivo)) {
            throw new PdfProcessamentoException("O arquivo não foi encontrado.");
        }

        try (PDDocument documento = Loader.loadPDF(arquivo.toFile())) {
            String texto = new PDFTextStripper().getText(documento);

            if (texto == null || texto.isBlank()) {
                throw new PdfProcessamentoException("O PDF não contém texto.");
            }

            return texto.strip();
        } catch (InvalidPasswordException e) {
            throw new PdfProcessamentoException("O PDF está protegido por senha.", e);
        } catch (IOException e) {
            throw new PdfProcessamentoException("Não foi possível ler o PDF.", e);
        }
    }
}
