package br.com.api.techchristian.arquivo_api.dto;

import java.util.UUID;

public record ArquivoResultadoMessage(
        UUID arquivoId,
        boolean sucesso,
        String textoExtraido,
        String mensagemErro

) {
}