package br.com.api.techchristian.arquivo_api.service;

import br.com.api.techchristian.arquivo_api.exception.ArmazenamentoException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class S3StorageService {
    private final S3Client s3Client;

    @Value("${aws.s3.bucket}")
    private String bucket;

    public String enviar(MultipartFile file){
        String chave = "pdfs/" + UUID.randomUUID() + ".pdf";

        //InputStream ler os dados do arquivo.
        try(InputStream entrada = file.getInputStream()){

            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(chave)
                    .contentType("application/pdf")
                    .build();

            // RequestBody verifica o tamanho do arquivo.
            s3Client.putObject(request, RequestBody.fromInputStream(entrada, file.getSize()));

            return chave;
        } catch (IOException | SdkException e){
            throw new ArmazenamentoException("Falha ao enviar o arquivo.");
        }
    }
    // Apaga o objeto, caso falhe depois do envio.
    public void apagar(String chave){
        try{
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(chave)
                    .build());
        } catch (SdkException e){
            log.warn("Não foi possível apagar o objeto {}", chave, e);
        }
    }
}
