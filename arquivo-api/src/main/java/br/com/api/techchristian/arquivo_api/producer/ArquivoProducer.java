package br.com.api.techchristian.arquivo_api.producer;

import br.com.api.techchristian.arquivo_api.database.model.ArquivoEntity;
import br.com.api.techchristian.arquivo_api.dto.ArquivoMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ArquivoProducer {
    private final RabbitTemplate rabbitTemplate;

    @Value(value = "${broker.queue.arquivo.arquivo-api}")
    private String queueArquivoProcessar;

    public void arquivoProcessar(ArquivoEntity arquivoEntity) {
        ArquivoMessage arquivoMessage =
                new ArquivoMessage(arquivoEntity.getId(), arquivoEntity.getCaminho());

        rabbitTemplate.convertAndSend(queueArquivoProcessar, arquivoMessage);

        log.info("Mensagem enviada para fila {}: arquivoId: {}", queueArquivoProcessar, arquivoEntity.getId()) ;
    }


}
