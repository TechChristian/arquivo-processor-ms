package br.com.api.techchristian.arquivo_api.consumer;

import br.com.api.techchristian.arquivo_api.dto.ArquivoResultadoMessage;
import br.com.api.techchristian.arquivo_api.service.ArquivoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ArquivoResultadoConsumer {

    private final ArquivoService arquivoService;

    // Escuta a fila arquivo.resultado (a que o worker alimenta).
    @RabbitListener(queues = "${broker.queue.arquivo.arquivo-worker}")
    public void receber(ArquivoResultadoMessage resultado) {
        log.info("Resultado recebido: arquivoId={}, sucesso={}",
                resultado.arquivoId(), resultado.sucesso());

        arquivoService.atualizarStatus(resultado);
    }
}
