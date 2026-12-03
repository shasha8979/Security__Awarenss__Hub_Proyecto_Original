package com.sah.views;

import com.vaadin.flow.component.upload.UploadI18N;

import java.util.List;

/**
 * Textos en español del componente Upload (trae los suyos en inglés).
 * Lo usan las cargas CSV de UsuarioView y EstudianteView.
 */
final class TextosCargaCsv {

    private TextosCargaCsv() {
    }

    /** El componente Upload trae sus textos en inglés; se traducen. */
    static UploadI18N espanol() {

        UploadI18N i18n = new UploadI18N();

        i18n.setAddFiles(new UploadI18N.AddFiles()
                .setOne("Seleccionar archivo CSV...")
                .setMany("Seleccionar archivos..."));

        i18n.setDropFiles(new UploadI18N.DropFiles()
                .setOne("o arrástralo aquí")
                .setMany("o arrástralos aquí"));

        i18n.setError(new UploadI18N.Error()
                .setTooManyFiles("Solo puedes subir un archivo a la vez.")
                .setFileIsTooBig("El archivo supera el máximo de 2 MB.")
                .setIncorrectFileType("El archivo debe tener extensión .csv."));

        i18n.setUploading(new UploadI18N.Uploading()
                .setStatus(new UploadI18N.Uploading.Status()
                        .setConnecting("Conectando...")
                        .setStalled("Detenido")
                        .setProcessing("Procesando archivo...")
                        .setHeld("En cola"))
                .setRemainingTime(new UploadI18N.Uploading.RemainingTime()
                        .setPrefix("tiempo restante: ")
                        .setUnknown("calculando tiempo restante"))
                .setError(new UploadI18N.Uploading.Error()
                        .setServerUnavailable("El servidor no responde.")
                        .setUnexpectedServerError("Error inesperado del servidor.")
                        .setForbidden("No tienes permiso para subir archivos.")));

        i18n.setUnits(List.of("B", "kB", "MB", "GB", "TB"));

        return i18n;
    }
}
