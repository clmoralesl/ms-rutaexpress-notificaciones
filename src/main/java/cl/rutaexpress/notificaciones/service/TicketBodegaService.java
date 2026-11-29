package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesTicketsPicking;
import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.TicketBodegaPayload;
import cl.rutaexpress.notificaciones.dto.TicketPickingGeneradoPayload;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.Barcode128;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class TicketBodegaService {

    private static final Logger log = LoggerFactory.getLogger(TicketBodegaService.class);
    private static final Pattern PATRON_CODIGO = Pattern.compile("^[A-Za-z0-9-]{1,50}$");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final PublicadorEventosBodega publicadorEventosBodega;
    private final Cache<String, byte[]> pdfCache;

    public TicketBodegaService(
            PublicadorEventosBodega publicadorEventosBodega,
            PropiedadesTicketsPicking propiedades) {
        this.publicadorEventosBodega = publicadorEventosBodega;

        long maximo = 5000;
        Duration duracion = Duration.ofDays(7);
        if (propiedades != null && propiedades.cache() != null) {
            maximo = propiedades.cache().maximo();
            duracion = propiedades.cache().duracion();
        }
        this.pdfCache = Caffeine.newBuilder()
                .maximumSize(maximo)
                .expireAfterWrite(duracion)
                .build();
    }

    public byte[] generarTicketPicking(MensajeEnvelope<TicketBodegaPayload> envelope) {
        if (envelope == null || envelope.datos() == null) {
            throw new IllegalArgumentException("Payload de ticket de bodega nulo");
        }

        TicketBodegaPayload datos = envelope.datos();
        String codigo = datos.codigoSeguimiento();
        if (codigo == null || !PATRON_CODIGO.matcher(codigo).matches()) {
            throw new IllegalArgumentException("Codigo de seguimiento invalido: " + codigo);
        }

        byte[] pdfBytes = generarPdf80mm(datos);
        pdfCache.put(codigo, pdfBytes);

        if (datos.ticketId() != null) {
            TicketPickingGeneradoPayload eventoPayload = new TicketPickingGeneradoPayload(
                    datos.ticketId(),
                    datos.envioId(),
                    datos.codigoSeguimiento(),
                    datos.zonaPicking()
            );
            MensajeEnvelope<TicketPickingGeneradoPayload> eventoEnvelope = new MensajeEnvelope<>(
                    RabbitMQConfig.TIPO_TICKET_GENERADO,
                    UUID.randomUUID().toString(),
                    LocalDateTime.now(),
                    envelope.traceId() != null ? envelope.traceId() : UUID.randomUUID().toString(),
                    envelope.correlationId() != null ? envelope.correlationId() : envelope.eventoId(),
                    eventoPayload
            );
            publicadorEventosBodega.publicarGenerado(eventoEnvelope);
        } else {
            log.warn("Mensaje antiguo sin ticketId recibido para envio {}: PDF generado y sin publicar evento", codigo);
        }

        log.info("Ticket picking generado: codigo={}, ticketId={}, zona={}, bytes={}",
                codigo, datos.ticketId(), datos.zonaPicking(), pdfBytes.length);

        return pdfBytes;
    }

    public Optional<byte[]> obtenerPdf(String codigo) {
        if (codigo == null || !PATRON_CODIGO.matcher(codigo).matches()) {
            return Optional.empty();
        }
        return Optional.ofNullable(pdfCache.getIfPresent(codigo));
    }

    private byte[] generarPdf80mm(TicketBodegaPayload datos) {
        try {
            // 80 mm = 226.8 pt
            Rectangle tamanoTicket = new Rectangle(226.8f, 340f);
            Document document = new Document(tamanoTicket, 8f, 8f, 8f, 8f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.open();

            Font fuenteTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font fuenteZona = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font fuenteTexto = FontFactory.getFont(FontFactory.HELVETICA, 8);
            Font fuenteBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);

            Paragraph pTitulo = new Paragraph("TICKET DE PICKING", fuenteTitulo);
            pTitulo.setAlignment(Element.ALIGN_CENTER);
            pTitulo.setSpacingAfter(4f);
            document.add(pTitulo);

            // Barcode128
            PdfContentByte cb = writer.getDirectContent();
            Barcode128 code128 = new Barcode128();
            code128.setCode(datos.codigoSeguimiento());
            code128.setCodeType(Barcode128.CODE128);
            Image imgBarcode = code128.createImageWithBarcode(cb, null, null);
            imgBarcode.setAlignment(Element.ALIGN_CENTER);
            imgBarcode.setSpacingAfter(4f);
            document.add(imgBarcode);

            // Ticket N
            String numTicket = datos.ticketId() != null ? String.valueOf(datos.ticketId()) : "S/N";
            Paragraph pTicket = new Paragraph("Ticket N: " + numTicket, fuenteBold);
            pTicket.setAlignment(Element.ALIGN_CENTER);
            document.add(pTicket);

            // Zona en grande
            String zona = datos.zonaPicking() != null ? datos.zonaPicking() : "ZONA-GENERAL";
            Paragraph pZona = new Paragraph(zona, fuenteZona);
            pZona.setAlignment(Element.ALIGN_CENTER);
            pZona.setSpacingAfter(6f);
            document.add(pZona);

            // Comuna y region de destino (sin calle ni direccion)
            Paragraph pDestino = new Paragraph();
            pDestino.add(new Chunk("Destino: ", fuenteBold));
            String comunaDest = datos.comunaDestino() != null ? datos.comunaDestino() : "";
            String regionDest = datos.regionDestino() != null ? " (" + datos.regionDestino() + ")" : "";
            pDestino.add(new Chunk(comunaDest + regionDest, fuenteTexto));
            document.add(pDestino);

            // Comuna de origen (sin calle ni direccion)
            Paragraph pOrigen = new Paragraph();
            pOrigen.add(new Chunk("Origen: ", fuenteBold));
            pOrigen.add(new Chunk(datos.comunaOrigen() != null ? datos.comunaOrigen() : "", fuenteTexto));
            document.add(pOrigen);

            // Peso
            Paragraph pPeso = new Paragraph();
            pPeso.add(new Chunk("Peso: ", fuenteBold));
            pPeso.add(new Chunk((datos.pesoKg() != null ? datos.pesoKg().toString() : "0") + " kg", fuenteTexto));
            document.add(pPeso);

            // Fecha de emision
            Paragraph pFecha = new Paragraph();
            pFecha.add(new Chunk("Emision: ", fuenteBold));
            LocalDateTime fecha = datos.fechaEmision() != null ? datos.fechaEmision() : LocalDateTime.now();
            pFecha.add(new Chunk(fecha.format(FORMATO_FECHA), fuenteTexto));
            document.add(pFecha);

            // Instrucciones
            if (datos.instrucciones() != null && !datos.instrucciones().isBlank()) {
                Paragraph pInst = new Paragraph();
                pInst.add(new Chunk("Instrucciones: ", fuenteBold));
                pInst.add(new Chunk(datos.instrucciones(), fuenteTexto));
                pInst.setSpacingBefore(4f);
                document.add(pInst);
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Error al generar PDF de ticket de picking para envio {}", datos.codigoSeguimiento(), e);
            throw new IllegalStateException("Error al generar PDF de ticket de picking", e);
        }
    }
}
