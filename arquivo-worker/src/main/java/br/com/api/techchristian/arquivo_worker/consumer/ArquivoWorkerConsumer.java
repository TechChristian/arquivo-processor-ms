package br.com.api.techchristian.arquivo_worker.consumer;

import br.com.api.techchristian.arquivo_worker.dto.ArquivoMessage;
import br.com.api.techchristian.arquivo_worker.dto.ArquivoResultadoMessage;
import br.com.api.techchristian.arquivo_worker.exception.PdfProcessamentoException;
import br.com.api.techchristian.arquivo_worker.producer.ArquivoResultadoProducer;
import br.com.api.techchristian.arquivo_worker.service.PdfExtratorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class ArquivoWorkerConsumer {
    private final PdfExtratorService extratorService;
    private final ArquivoResultadoProducer producer;

    @RabbitListener(queues = "${broker.queue.arquivo.arquivo-api}")
    public void receber(ArquivoMessage mensagem) {
        log.info("Mensagem recebida: arquivoId={}", mensagem.arquivoId());

        ArquivoResultadoMessage resultado;

        try{
            // extrai o texto e monta o resultado de sucesso.
            String texto = extratorService.extrairTexto(mensagem.caminho());
            resultado = new ArquivoResultadoMessage(mensagem.arquivoId(), true, texto, null);
        } catch (PdfProcessamentoException e){
            log.warn("Falha ao processar arquivoId={}: {}", mensagem.arquivoId(), e.getMessage());
            resultado  = new ArquivoResultadoMessage(mensagem.arquivoId(), false, null, e.getMessage());
        } catch (Exception e) {
        // Detalhe técnico só no log; o usuário recebe um texto genérico.
        log.error("Erro inesperado ao processar arquivoId={}", mensagem.arquivoId(), e);
        resultado = new ArquivoResultadoMessage(
                mensagem.arquivoId(), false, null, "Erro inesperado ao processar o PDF.");
    }
        producer.enviar(resultado);
    }
}
