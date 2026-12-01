package br.com.api.techchristian.arquivo_worker.dto;

import java.util.UUID;

public record ArquivoMessage(
        UUID arquivoId,
        String caminho
) {}

