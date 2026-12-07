package co.bancoandino.transferencias.dominio.modelo;

/**
 * Motivos de rechazo de un intento de transferencia.
 * ORIGEN_NO_AUTORIZADO es interno: se registra para auditoría pero se responde como 403, no como 422.
 */
public enum MotivoRechazo {
    SALDO_INSUFICIENTE,
    LIMITE_DIARIO,
    CUENTA_NO_OPERA,
    MISMA_CUENTA,
    CUENTA_INEXISTENTE,
    ORIGEN_NO_AUTORIZADO
}
