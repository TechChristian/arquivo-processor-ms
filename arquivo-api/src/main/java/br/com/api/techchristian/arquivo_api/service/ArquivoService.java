package br.com.api.techchristian.arquivo_api.service;


import br.com.api.techchristian.arquivo_api.database.enums.ArquivoStatus;
import br.com.api.techchristian.arquivo_api.database.model.ArquivoEntity;
import br.com.api.techchristian.arquivo_api.database.repository.IArquivoRepository;
import br.com.api.techchristian.arquivo_api.dto.*;
import br.com.api.techchristian.arquivo_api.exception.ArmazenamentoException;
import br.com.api.techchristian.arquivo_api.exception.ArquivoInvalidoException;
import br.com.api.techchristian.arquivo_api.exception.ArquivoNaoEncontradoException;
import br.com.api.techchristian.arquivo_api.mapper.ArquivoMapper;
import br.com.api.techchristian.arquivo_api.producer.ArquivoProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArquivoService {
    private final IArquivoRepository arquivoRepository;
    private final ArquivoMapper arquivoMapper;
    private final ArquivoProducer arquivoProducer;

    @Value("${app.uploads-dir}")
    private String uploadsDir;

    public ArquivoUploadResponse upload(ArquivoUploadRequest request) {

        MultipartFile file = request.file();
        validar(file);

        log.info("Arquivo upload recebido:nome={}, tamanho={} bytes",
                file.getOriginalFilename(), file.getSize());

        Path destino = armazenar(file);

        try {
            ArquivoEntity arquivoRequestEntity = ArquivoMapper.toEntity(request, destino.toString());
            arquivoRepository.save(arquivoRequestEntity);

            // envia para fila de processamento.
            arquivoProducer.arquivoProcessar(arquivoRequestEntity);

            return ArquivoMapper.toUploadResponse(arquivoRequestEntity);
        }catch (RuntimeException e){
            apagar(destino);
            throw e;
        }

    }

    private void validar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            log.info("Arquivo vazio ou nullo.");
            throw new ArquivoInvalidoException("O arquivo está vazio");
        }
        if (!"application/pdf".equals(file.getContentType())) {
            throw new ArquivoInvalidoException("apenas arquivos PDF são permitidos.");
        }
    }

    private Path armazenar(MultipartFile file) {
        try {
            Path pasta = Path.of(uploadsDir);
            Files.createDirectories(pasta);

            Path destino = pasta.resolve(UUID.randomUUID() + ".pdf");
            file.transferTo(destino);
            return destino;
        }catch (IOException e){
            throw new ArmazenamentoException("Falha ao salvar o arquivo");
        }
    }

    private void apagar(Path caminho) {
        try {
            Files.deleteIfExists(caminho);
        }catch (IOException e) {
            log.warn("Falha ao deletar o arquivo {}",  caminho, e);
        }
    }

    @Transactional(readOnly = true)
    public ArquivoDetalhesResponse buscarArquivoId(UUID arquivoId) {

        ArquivoEntity entity = buscarId(arquivoId);

        return arquivoMapper.toResponseDetalhes(entity);
    }

    private ArquivoEntity buscarId(UUID arquivoId) {
        return arquivoRepository.findById(arquivoId)
                .orElseThrow(
                        () -> new ArquivoNaoEncontradoException("Arquivo não encontrado.")
                );

    }

    @Transactional
    public void atualizarStatus(ArquivoResultadoMessage resultado) {
        Optional<ArquivoEntity> encontrado = arquivoRepository.findById(resultado.arquivoId());

        if(encontrado.isEmpty()){
            log.warn("Resultado recebido para arquivo inexistente: {}", resultado.arquivoId());
            return;
        }

        ArquivoEntity arquivoEntity = encontrado.get();

        if(arquivoEntity.getArquivoStatus() == ArquivoStatus.CONCLUIDO || arquivoEntity.getArquivoStatus() == ArquivoStatus.ERRO){
            log.warn("Arquivo {} já finalizado.", arquivoEntity.getId());
            return;
        }

        if(resultado.sucesso()){
            arquivoEntity.setArquivoStatus(ArquivoStatus.CONCLUIDO);
            arquivoEntity.setTextoExtraido(resultado.textoExtraido());
        }else {
            arquivoEntity.setArquivoStatus(ArquivoStatus.ERRO);
            arquivoEntity.setMensagemErro(resultado.mensagemErro());
        }
    }
}

