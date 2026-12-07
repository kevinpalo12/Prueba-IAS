package co.bancoandino.transferencias.dominio.modelo;

/**
 * Constantes y cálculos de negocio de las transferencias (sección 4.2 y glosario 4.3).
 * Las mismas cifras se replican en el frontend (validacion.ts) como contrato espejo.
 */
public final class ReglasTransferencia {

    public static final long MONTO_MINIMO = 1_000;
    public static final long MONTO_MAXIMO = 5_000_000;
    public static final long LIMITE_DIARIO = 5_000_000;
    public static final int DESCRIPCION_MAXIMO = 60;

    /** GMF: 4 por mil sobre el monto debitado. */
    private static final long GMF_POR_MIL = 4;

    private ReglasTransferencia() {
    }

    /**
     * Calcula el GMF de un débito redondeando al peso hacia arriba, con aritmética entera exacta.
     *
     * @param monto      monto transferido en pesos
     * @param exentaGmf  si la cuenta origen está exenta
     * @return el GMF en pesos; 0 si la cuenta está exenta
     */
    public static long calcularGmf(long monto, boolean exentaGmf) {
        if (exentaGmf) {
            return 0;
        }
        return (monto * GMF_POR_MIL + 999) / 1000;
    }
}
