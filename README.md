# arquivo-processor

Plataforma de processamento assíncrono de PDFs, distribuída com microsserviços, comunicação assíncrona e integração entre serviços.

O usuário envia um PDF, a API responde na hora e um worker extrai o texto em segundo plano. O resultado fica disponível para consulta, junto com o status do processamento.

## Tecnologias

- Java 21 (Spring Boot 4)
- Spring Web
- Spring Data JPA
- Spring AMQP
- PostgreSQL
- RabbitMQ
- Apache PDFBox
- Maven
- Docker e Docker Compose

## Microsserviços

- **arquivo-api**: recebe o upload, valida e salva o PDF, registra o arquivo no banco e publica a mensagem na fila. Também expõe a consulta e atualiza o registro quando o resultado volta.
- **arquivo-worker**: consome a fila, abre o PDF, extrai o texto e devolve o resultado por outra fila. Ele não acessa o banco de dados.

## Mensageria

| Queue               | Routing Key         | Produtor                  | Consumidor                |
|:--------------------|:--------------------|:--------------------------|:--------------------------|
| `arquivo.processar` | `arquivo.processar` | Arquivo Producer (API)    | Arquivo Worker Consumer   |
| `arquivo.resultado` | `arquivo.resultado` | Resultado Producer (Worker) | Resultado Consumer (API) |

- **arquivo.processar** - publicada pela API depois de salvar o PDF e gravar o registro, iniciando o processamento. Leva o `arquivoId` e o `caminho` do arquivo. O PDF nunca trafega pela fila.
- **arquivo.resultado** - publicada pelo worker ao terminar, com sucesso ou erro, permitindo que a API atualize o status para **CONCLUIDO** ou **ERRO**. Leva `arquivoId`, `sucesso`, `textoExtraido` e `mensagemErro`.

## Fluxo do sistema

1. Recebimento do upload. O cliente faz uma requisição HTTP (POST, `multipart/form-data`) com o PDF, que chega ao arquivo-api.
2. A API valida o arquivo: ele não pode estar vazio e precisa ser um PDF.
3. Pós validação

- Arquivo inválido -> o upload é rejeitado (`400 Bad Request`), sem persistência e sem publicação de evento.
- Arquivo válido -> o PDF é salvo com nome único (UUID), o registro é persistido com o status `PENDENTE` e a mensagem é publicada na fila `arquivo.processar`. A API responde `202 Accepted` com o id.

4. Consumo assíncrono. O Arquivo Worker Consumer consome a mensagem, abre o PDF no caminho informado e extrai o texto com o PDFBox.
5. Resultado do processamento

- Sucesso -> o worker publica na fila `arquivo.resultado` com `sucesso = true` e o texto extraído.
- Falha (arquivo não encontrado, PDF protegido por senha, corrompido ou sem texto) -> o worker publica com `sucesso = false` e uma mensagem de erro amigável. Ele sempre responde, para nenhum registro ficar eternamente `PENDENTE`.

6. Atualização do registro. O consumidor de resultado, na API, atualiza o status do arquivo para `CONCLUIDO` (com o texto extraído) ou `ERRO` (com o motivo).
7. Consulta. O cliente faz um GET pelo id e recebe o status e, quando concluído, o texto extraído.

## API

| Método | Endpoint                | Descrição                                           | Resposta       |
|:-------|:------------------------|:----------------------------------------------------|:---------------|
| `POST` | `/v1/api/arquivos`      | Envia um PDF (`multipart/form-data`, campo `file`)  | `202 Accepted` |
| `GET`  | `/v1/api/arquivos/{id}` | Consulta o status e o texto extraído                | `200 OK`       |

**Enviando um PDF**

No Postman, use `POST`, aba **Body**, **form-data**, chave `file` do tipo **File**.

```json
{
  "id": "9314b10d-0432-41c1-84f4-0cf449384d73",
  "status": "PENDENTE"
}
```

**Consultando o resultado**

```bash
 http://localhost:8080/v1/api/arquivos/9314b10d-0432-41c1-84f4-0cf449384d73
```

```json
{
  "id": "9314b10d-0432-41c1-84f4-0cf449384d73",
  "nomeOriginal": "documento.pdf",
  "contentType": "application/pdf",
  "tamanhoBytes": 76829,
  "status": "CONCLUIDO",
  "textoExtraido": "Texto extraído do PDF...",
  "mensagemErro": null,
  "criadoEm": "2026-12-10T12:52:32.533542Z",
  "atualizadoEm": "2026-12-10T12:52:34.101200Z"
}
```

**Status:** `PENDENTE`, `CONCLUIDO` e `ERRO`.

**Erros**

| Situação                                              | Código                     |
|:------------------------------------------------------|:---------------------------|
| Arquivo vazio, que não é PDF, ou campo `file` ausente | `400 Bad Request`          |
| Arquivo não encontrado                                | `404 Not Found`            |
| Arquivo maior que o limite permitido                  | `413 Content Too Large`    |
| Falha ao gravar o arquivo no disco                    | `500 Internal Server Error`|

```json
{
  "path": "/v1/api/arquivos",
  "method": "POST",
  "status": 400,
  "statusText": "Bad Request",
  "message": "Apenas arquivos PDF são permitidos."
}
```

## Como executar com Docker

Pré-requisitos: [Docker Desktop](https://www.docker.com/products/docker-desktop/) (ou Docker Engine com o plugin Compose) e Git.

**1. Clone o repositório**

```bash
git clone https://github.com/TechChristian/arquivo-processor-ms.git
cd arquivo-processor-ms
```

**2. Crie o `.env` a partir do exemplo**

```bash
cp .env.example .env
```

Abra o `.env` e troque os valores `YOUR_...` por usuários e senhas de sua escolha.

**3. Crie o `application.yaml` de cada serviço a partir do exemplo**

```bash
cp arquivo-api/src/main/resources/application-example.yaml arquivo-api/src/main/resources/application.yaml
cp arquivo-worker/src/main/resources/application-example.yaml arquivo-worker/src/main/resources/application.yaml
```

Esses arquivos ficam fora do Git e são copiados para dentro da imagem durante o build, por isso precisam existir antes do próximo passo.

**4. Suba tudo**

```bash
docker compose up -d --build
```

O primeiro build demora alguns minutos, porque o Maven compila os dois projetos dentro do Docker.

**5. Confira os containers**

```bash
docker compose ps
```

Devem aparecer quatro serviços: `postgres`, `rabbitmq`, `arquivo-api` e `arquivo-worker`.

**6. Teste**

Envie um PDF e consulte o resultado, como mostrado na seção [API](#api). O painel do RabbitMQ fica em `http://localhost:15672`, com o usuário e a senha definidos em `RABBITMQ_USER` e `RABBITMQ_PASSWORD`.

**Comandos úteis**

```bash
# Acompanhar os logs de um serviço
docker compose logs -f arquivo-api
docker compose logs -f arquivo-worker

# Parar os containers (mantém banco e arquivos)
docker compose down

# Parar e apagar também os volumes (banco e PDFs)
docker compose down -v

# Reconstruir depois de alterar o código ou os arquivos de configuração
docker compose up -d --build
```

> Se você mudar as credenciais do RabbitMQ ou do PostgreSQL depois de já ter subido o ambiente uma vez, rode `docker compose down -v` antes de subir novamente. Os usuários só são criados na primeira inicialização.

## Arquivos de configuração

Nenhum arquivo com credenciais é versionado. O repositório traz apenas os exemplos abaixo.

### `.env.example`

```env
# DATABASE CONFIGURATION
POSTGRES_DATABASE=ms-arquivo
POSTGRES_USER=YOUR_USER
POSTGRES_PASSWORD=YOUR_PASSWORD

# RABBITMQ CONFIGURATION
RABBITMQ_USER=YOUR_USER_RABBITMQ
RABBITMQ_PASSWORD=YOUR_PASSWORD_RABBITMQ
RABBITMQ_URL=amqp://YOUR_USER_RABBITMQ:YOUR_PASSWORD_RABBITMQ@rabbitmq:5672

# UPLOADS (caminho dentro do container)
UPLOADS_DIR=/app/uploads
```

- Não coloque espaços ao redor do `=`.
- O usuário e a senha dentro de `RABBITMQ_URL` precisam ser **iguais** a `RABBITMQ_USER` e `RABBITMQ_PASSWORD`.
- O host `rabbitmq` é o nome do serviço no Docker Compose. Dentro dos containers, `localhost` não funciona.
- Use senhas apenas com letras e números. Caracteres como `@`, `:` e `/` quebram a URL do RabbitMQ.

### `application-example.yaml` (arquivo-api)

```yaml
server:
  port: 8080

spring:
  application:
    name: arquivo-api

  rabbitmq:
    # Em Docker, o valor vem da variável RABBITMQ_URL do .env
    addresses: ${RABBITMQ_URL}
    listener:
      simple:
        # Evita que uma mensagem com erro volte para a fila em loop
        default-requeue-rejected: false

  # Em Docker, estes valores são sobrescritos pelas variáveis do docker-compose.
  # Ao rodar fora do Docker, ajuste conforme o seu PostgreSQL local.
  datasource:
    url: jdbc:postgresql://localhost:5432/ms-arquivo
    username: YOUR_USERNAME_POSTGRES
    password: YOUR_PASSWORD_POSTGRES

  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true
    properties:
      hibernate:
        format_sql: true
        
broker:
  queue:
    arquivo:
      arquivo-api: arquivo.processar
      arquivo-worker: arquivo.resultado

app:
  # Pasta onde os PDFs são salvos. Em Docker, o valor vem de UPLOADS_DIR.
  # Ao rodar fora do Docker, use um caminho absoluto da sua máquina.
  uploads-dir: /app/uploads
```

### `application-example.yaml` (arquivo-worker)

```yaml
spring:
  application:
    name: arquivo-worker

  rabbitmq:
    # Em Docker, o valor vem da variável RABBITMQ_URL do .env
    addresses: ${RABBITMQ_URL}
    listener:
      simple:
        # Evita que uma mensagem com erro volte para a fila em loop
        default-requeue-rejected: false

broker:
  queue:
    arquivo:
      arquivo-api: arquivo.processar
      arquivo-worker: arquivo.resultado
```

O worker não tem servidor web nem banco de dados: ele só conversa com o RabbitMQ.

## Próximos passos

**AWS**

- [ ] Salvar os PDFs no **Amazon S3**, no lugar da pasta local, enviando a chave do objeto na mensagem em vez do caminho em disco
- [ ] Subir uma **instância EC2** para rodar o Docker Compose na AWS
- [ ] Conectar a aplicação aos recursos da AWS (credenciais via perfil IAM, sem chaves no código)

**Outras melhorias**

- [ ] Retry com backoff e **Dead Letter Queue** para mensagens que falham
- [ ] Testes unitários e de integração (Testcontainers)
- [ ] Pipeline de CI com GitHub Actions
- [ ] Documentação interativa da API com Swagger
