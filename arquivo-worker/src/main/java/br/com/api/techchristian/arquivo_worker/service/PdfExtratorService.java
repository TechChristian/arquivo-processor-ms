package br.com.api.techchristian.arquivo_worker.service;

import br.com.api.techchristian.arquivo_worker.exception.PdfProcessamentoException;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
@RequiredArgsConstructor
public class PdfExtratorService {

private final S3StorageService s3StorageService;

    public String extrairTexto(String chave) {

        byte [] conteudo = s3StorageService.baixar(chave);

        try (PDDocument documento = Loader.loadPDF(conteudo)) {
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
