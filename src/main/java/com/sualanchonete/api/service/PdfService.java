package com.sualanchonete.api.service;

import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

@Service
public class PdfService {
    private final FinanceService financeService;

    public PdfService(FinanceService financeService) {
        this.financeService = financeService;
    }

    public byte[] financialReport(LocalDate start, LocalDate end) {
        Map<String, Object> report = financeService.report(start, end);
        String text = """
                Relatorio financeiro
                Periodo: %s ate %s
                Vendas validas: R$ %s
                Gastos: R$ %s
                Lucro/Prejuizo: R$ %s
                Pedidos pagos validos: %s
                Gastos registrados: %s
                """.formatted(
                report.get("inicio"),
                report.get("fim"),
                report.get("vendas"),
                report.get("gastos"),
                report.get("lucro"),
                report.get("pedidosPagosValidos"),
                report.get("gastosRegistrados"));
        return simplePdf(text);
    }

    private byte[] simplePdf(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String escaped = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        String stream = "BT /F1 14 Tf 50 780 Td 18 TL ";
        for (String line : escaped.split("\\R")) {
            stream += "(" + line + ") Tj T* ";
        }
        stream += "ET";
        byte[] streamBytes = stream.getBytes(StandardCharsets.ISO_8859_1);
        String header = "%PDF-1.4\n";
        String obj1 = "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n";
        String obj2 = "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n";
        String obj3 = "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj\n";
        String obj4 = "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n";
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
}
