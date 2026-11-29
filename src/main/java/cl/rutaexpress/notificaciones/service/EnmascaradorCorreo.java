package cl.rutaexpress.notificaciones.service;

public final class EnmascaradorCorreo {

    private EnmascaradorCorreo() { }

    public static String enmascarar(String correo) {
        if (correo == null || correo.isBlank()) {
            return "(sin correo)";
        }
        int arroba = correo.lastIndexOf('@');
        if (arroba <= 0 || arroba == correo.length() - 1) {
            return "***";
        }
        return new String(Character.toChars(correo.codePointAt(0))) + "***" + correo.substring(arroba);
    }
}
