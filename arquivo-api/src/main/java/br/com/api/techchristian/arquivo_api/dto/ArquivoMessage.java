package br.com.api.techchristian.arquivo_api.dto;

import java.util.UUID;

public record ArquivoMessage(
        UUID arquivoId,
        String caminho
) {}
