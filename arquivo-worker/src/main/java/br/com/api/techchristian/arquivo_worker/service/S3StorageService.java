package br.com.api.techchristian.arquivo_worker.service;

import br.com.api.techchristian.arquivo_worker.exception.PdfProcessamentoException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

@Service
@RequiredArgsConstructor
public class S3StorageService {

    private final S3Client s3Client;

    @Value("${aws.s3.bucket}")
    private String bucket;

    // Baixa o objeto inteiro e devolve os bytes do PDF.
    public byte[] baixar(String chave) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(chave)
                    .build();

            return s3Client.getObjectAsBytes(request).asByteArray();

        } catch (NoSuchKeyException e) {
            throw new PdfProcessamentoException("O arquivo não foi encontrado.", e);

        } catch (SdkException e) {
            throw new PdfProcessamentoException("Não foi possível baixar o arquivo.", e);
        }
    }
}