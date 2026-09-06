package com.sualanchonete.api.service;

import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

@Service
public class PdfService {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final FinanceService financeService;

    public PdfService(FinanceService financeService) {
        this.financeService = financeService;
    }

    public byte[] financialReport(LocalDate start, LocalDate end) {
        Map<String, Object> report = financeService.report(start, end);
        @SuppressWarnings("unchecked")
        Map<String, Object> cash = (Map<String, Object>) report.get("caixa");

        String formattedStart = start.format(DATE_FMT);
        String formattedEnd = end.format(DATE_FMT);

        StringBuilder sb = new StringBuilder();
        sb.append("PROJETO JANHES - RELATORIO FINANCEIRO\n");
        sb.append("========================================\n");
        sb.append("Periodo: ").append(formattedStart).append(" ate ").append(formattedEnd).append("\n\n");
        sb.append("RESUMO DAS OPERACOES:\n");
        sb.append("- Vendas validas:     R$ ").append(formatMoney(report.get("vendas"))).append("\n");
        sb.append("- Gastos registrados: R$ ").append(formatMoney(report.get("gastos"))).append("\n");
        sb.append("- Resultado liquido:  R$ ").append(formatMoney(report.get("lucro"))).append("\n\n");
        sb.append("ESTATISTICAS:\n");
        sb.append("- Pedidos pagos validos: ").append(report.get("pedidosPagosValidos")).append("\n");
        sb.append("- Despesas lancadas:     ").append(report.get("gastosRegistrados")).append("\n\n");

        if (cash != null) {
            sb.append("DETALHAMENTO DO CAIXA POR FORMA DE PAGAMENTO:\n");
            sb.append("- Dinheiro:       R$ ").append(formatMoney(cash.get("dinheiro"))).append("\n");
            sb.append("- PIX:            R$ ").append(formatMoney(cash.get("pix"))).append("\n");
            sb.append("- Cartao Credito: R$ ").append(formatMoney(cash.get("cartaoCredito"))).append("\n");
            sb.append("- Cartao Debito:  R$ ").append(formatMoney(cash.get("cartaoDebito"))).append("\n");
            sb.append("- Vale Refeicao:  R$ ").append(formatMoney(cash.get("valeRefeicao"))).append("\n");
            sb.append("- Total Caixa:    R$ ").append(formatMoney(cash.get("total"))).append("\n\n");
        }

        sb.append("Emitido em: ").append(LocalDate.now().format(DATE_FMT)).append(" pelo Sistema Janhes\n");

        return simplePdf(sb.toString());
    }

    private String formatMoney(Object val) {
        if (val == null) return "0,00";
        BigDecimal amount;
        if (val instanceof BigDecimal bd) {
            amount = bd;
        } else {
            try {
                amount = new BigDecimal(val.toString());
            } catch (Exception e) {
                return "0,00";
            }
        }
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.of("pt", "BR"));
        symbols.setDecimalSeparator(',');
        symbols.setGroupingSeparator('.');
        DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
        return df.format(amount);
    }

    private byte[] simplePdf(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String cleanText = normalizeAscii(text);
        String escaped = cleanText.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        
        StringBuilder streamBuilder = new StringBuilder("BT /F1 12 Tf 45 780 Td 16 TL ");
        for (String line : escaped.split("\\R")) {
            streamBuilder.append("(").append(line).append(") Tj T* ");
        }
        streamBuilder.append("ET");
        String stream = streamBuilder.toString();
        byte[] streamBytes = stream.getBytes(StandardCharsets.ISO_8859_1);

        String header = "%PDF-1.4\n";
        String obj1 = "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n";
        String obj2 = "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n";
        String obj3 = "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj\n";
        String obj4 = "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Courier >> endobj\n";
        String obj5 = "5 0 obj << /Length " + streamBytes.length + " >> stream\n" + stream + "\nendstream endobj\n";
        
        String body = header + obj1 + obj2 + obj3 + obj4 + obj5;
        String xref = "xref\n0 6\n0000000000 65535 f \n";
        int offset = header.length();
        for (String obj : new String[]{obj1, obj2, obj3, obj4, obj5}) {
            xref += "%010d 00000 n \n".formatted(offset);
            offset += obj.length();
        }
        String trailer = "trailer << /Root 1 0 R /Size 6 >>\nstartxref\n" + body.length() + "\n%%EOF";
        out.writeBytes(body.getBytes(StandardCharsets.ISO_8859_1));
        out.writeBytes((xref + trailer).getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private String normalizeAscii(String input) {
        if (input == null) return "";
        return java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("[^\\x20-\\x7E\\n\\r]", " ");
    }
}
