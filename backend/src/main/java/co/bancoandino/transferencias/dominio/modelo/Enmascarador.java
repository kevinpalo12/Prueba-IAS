package co.bancoandino.transferencias.dominio.modelo;

/**
 * Enmascara números de cuenta de terceros: solo se muestran los últimos cuatro dígitos (glosario 4.3).
 */
public final class Enmascarador {

    private Enmascarador() {
    }

    public static String cuenta(String numero) {
        if (numero == null || numero.length() <= 4) {
            return "XXXXXX";
        }
        return "XXXXXX" + numero.substring(numero.length() - 4);
    }
}
