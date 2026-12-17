# arquivo-processor

Plataforma de processamento assíncrono de PDFs, distribuída com microsserviços, comunicação assíncrona e integração entre serviços.

O usuário envia um PDF, a API responde na hora e um worker extrai o texto em segundo plano. O resultado fica disponível para consulta, junto com o status do processamento.

## Tecnologias

- **Backend**: Java 21, Spring Boot 4 (Web, Data JPA, AMQP), Lombok, Apache PDFBox
- **Mensageria e dados**: RabbitMQ, PostgreSQL
- **Cloud**: Amazon S3, IAM, EC2
- **Infraestrutura**: Docker, Docker Compose, Maven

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
- Se a gravação no banco ou a publicação na fila falharem, o objeto recém-enviado é removido do bucket, para não sobrar arquivo órfão.

4. Consumo assíncrono. O Arquivo Worker Consumer consome a mensagem, baixa o PDF do S3 usando a chave informada e extrai o texto com o PDFBox.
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
| Falha ao enviar o arquivo ao S3                   | `500 Internal Server Error`|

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
AWS com um bucket S3.

### Configuração da AWS (uma vez)

**1. Crie o bucket**

No console da AWS, abra **S3 → Create bucket**. Escolha um nome único e a região, e mantenha o **Block all public access** ligado. Anote o nome e a região.

**2. Crie a policy IAM**

Em **IAM → Policies → Create policy**, aba **JSON**, troque `NOME-DO-BUCKET` pelo nome do seu bucket (nos dois lugares):

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "ObjetosDoBucket",
      "Effect": "Allow",
      "Action": [
        "s3:PutObject",
        "s3:GetObject",
        "s3:DeleteObject"
      ],
      "Resource": "arn:aws:s3:::NOME-DO-BUCKET/*"
    },
    {
      "Sid": "ListarOBucket",
      "Effect": "Allow",
      "Action": "s3:ListBucket",
      "Resource": "arn:aws:s3:::NOME-DO-BUCKET"
    }
  ]
}
```

A policy segue o princípio do menor privilégio: só enviar, ler, apagar e listar, e apenas nesse bucket.

**3. Crie um usuário IAM para uso local**

Em **IAM → Users → Create user**, sem acesso ao console, anexe a policy criada. Depois, em **Security credentials → Create access key**, escolha o caso de uso **Command Line Interface (CLI)** e guarde a Access key ID e a Secret access key. Nunca crie chaves de acesso para o usuário root.

Esse usuário serve apenas para rodar o projeto na sua máquina. Apague a chave quando não precisar mais dela.

**1. Clone o repositório**

```bash
git clone https://github.com/TechChristian/arquivo-processor-ms.git
cd arquivo-processor-ms
```

**2. Crie o `.env` a partir do exemplo**

```bash
cp .env.example .env
```

Abra o `.env` e troque os valores `YOUR_...` por usuários e senhas de sua escolha, além do nome do bucket, da região e das chaves da AWS.

**3. Crie o `application.yaml` de cada serviço a partir do exemplo**

```bash
cp arquivo-api/src/main/resources/application-example.yaml arquivo-api/src/main/resources/application.yaml
cp arquivo-worker/src/main/resources/application-example.yaml arquivo-worker/src/main/resources/application.yaml
```

Esses arquivos ficam fora do Git e são copiados para dentro da imagem durante o build, por isso precisam existir antes do próximo passo.

**4. Crie o `docker-compose.override.yml`**

Este arquivo passa as chaves da AWS aos containers e existe **somente na sua máquina**. O motivo está em [docker-compose.override.yml](#docker-composeoverrideyml-credenciais-locais-da-aws).

```bash
cat > docker-compose.override.yml <<'EOF'
services:
  arquivo-api:
    environment:
      AWS_ACCESS_KEY_ID: ${AWS_ACCESS_KEY_ID}
      AWS_SECRET_ACCESS_KEY: ${AWS_SECRET_ACCESS_KEY}
  arquivo-worker:
    environment:
      AWS_ACCESS_KEY_ID: ${AWS_ACCESS_KEY_ID}
      AWS_SECRET_ACCESS_KEY: ${AWS_SECRET_ACCESS_KEY}
EOF
```

Confirme que `docker-compose.override.yml` e `.env` estão no `.gitignore` antes de qualquer commit.

**5. Suba tudo**

```bash
docker compose up -d --build
```

O primeiro build demora alguns minutos, porque o Maven compila os dois projetos dentro do Docker.

**6. Confira os containers**

```bash
docker compose ps
```

Devem aparecer quatro serviços: `postgres`, `rabbitmq`, `arquivo-api` e `arquivo-worker`.

**7. Teste**

Envie um PDF e consulte o resultado, como mostrado na seção [API](#api). O objeto enviado aparece no bucket, na pasta `pdfs/`, e o painel do RabbitMQ fica em `http://localhost:15672`, com o usuário e a senha definidos em `RABBITMQ_USER` e `RABBITMQ_PASSWORD`.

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

#Listar os PDFs no bucket.
aws s3 ls s3://NOME-DO-BUCKET/pdfs/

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
 
# AWS CONFIGURATION
AWS_REGION=us-east-1
AWS_S3_BUCKET=YOUR_BUCKET_NAME
 
# AWS CREDENTIALS (SOMENTE PARA USO LOCAL, lidas pelo docker-compose.override.yml)
# Na EC2, NAO defina estas variaveis: a role da instancia fornece as credenciais.
AWS_ACCESS_KEY_ID=YOUR_ACCESS_KEY_ID
AWS_SECRET_ACCESS_KEY=YOUR_SECRET_ACCESS_KEY
```

- Não coloque espaços ao redor do `=`.
- O usuário e a senha dentro de `RABBITMQ_URL` precisam ser **iguais** a `RABBITMQ_USER` e `RABBITMQ_PASSWORD`.
- O host `rabbitmq` é o nome do serviço no Docker Compose. Dentro dos containers, `localhost` não funciona.
- Use senhas apenas com letras e números. Caracteres como `@`, `:` e `/` quebram a URL do RabbitMQ.
- `AWS_REGION` precisa ser a **mesma região do bucket**.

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
aws:
  region: ${AWS_REGION}
  s3:
    bucket: ${AWS_S3_BUCKET}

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
aws:
  region: ${AWS_REGION}
  s3:
    bucket: ${AWS_S3_BUCKET}
```
### `docker-compose.override.yml` (credenciais locais da AWS)

O Docker Compose carrega automaticamente o `docker-compose.override.yml` quando ele existe na mesma pasta do `docker-compose.yml`, juntando os dois. O conteúdo do arquivo está no passo 4 do [passo a passo](#passo-a-passo).

**Por que usar um override**

O SDK da AWS procura credenciais em uma ordem padrão: variáveis de ambiente, perfil da AWS CLI e, por último, a **role da instância EC2**. O código da aplicação é o mesmo em todos os ambientes e não tem nenhuma chave. O que muda é como as credenciais chegam ao container:

| Onde roda                 | Arquivos carregados                                 | Como as credenciais chegam           |
|:--------------------------|:----------------------------------------------------|:-------------------------------------|
| Máquina local             | `docker-compose.yml` + `docker-compose.override.yml` | Chaves do `.env` viram variáveis do container |
| EC2 (planejado)           | somente `docker-compose.yml`                        | Role IAM anexada à instância, sem chaves |

O override existe pelos seguintes motivos:

- **Segurança**: as chaves ficam fora do `docker-compose.yml` versionado. O override e o `.env` estão no `.gitignore` e nunca vão para o repositório.
- **Mesmo compose em todos os ambientes**: o `docker-compose.yml` não muda entre a máquina local e a EC2. Só o override, que é local, acrescenta as chaves.
- **Evita que a EC2 tente usar chaves que não existem**: se o compose principal referenciasse `${AWS_ACCESS_KEY_ID}` e a variável não estivesse definida, o Compose a criaria **vazia** dentro do container, o que pode impedir o SDK de chegar à role da instância. Com as chaves no override, na EC2 essas variáveis simplesmente não existem.

**Regras**

- Não versione o `docker-compose.override.yml` nem o `.env`.
- Não crie o override na EC2 e não coloque `AWS_ACCESS_KEY_ID` nem `AWS_SECRET_ACCESS_KEY` no `.env` de lá.
- Na EC2, anexe à instância uma role com a policy do bucket e configure o limite de saltos dos metadados (*metadata response hop limit*) como `2`, para que os containers consigam obter as credenciais da role.
- Apague a access key do usuário IAM local quando terminar os testes.
 

