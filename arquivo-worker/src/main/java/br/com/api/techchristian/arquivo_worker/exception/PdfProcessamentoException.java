package br.com.api.techchristian.arquivo_worker.exception;

public class PdfProcessamentoException extends RuntimeException {
    public PdfProcessamentoException(String mensagem) {
        super(mensagem);
    }

    public PdfProcessamentoException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
