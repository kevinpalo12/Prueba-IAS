package co.bancoandino.transferencias.dominio.modelo;

/**
 * Estado operativo de una cuenta (glosario 4.3).
 * ACTIVA opera sin restricción; EMBARGADA puede recibir pero no debitar; INACTIVA no puede debitar ni recibir.
 */
public enum EstadoCuenta {
    ACTIVA(true, true),
    EMBARGADA(false, true),
    INACTIVA(false, false);

    private final boolean puedeDebitar;
    private final boolean puedeRecibir;

    EstadoCuenta(boolean puedeDebitar, boolean puedeRecibir) {
        this.puedeDebitar = puedeDebitar;
        this.puedeRecibir = puedeRecibir;
    }

    public boolean puedeDebitar() {
        return puedeDebitar;
    }

    public boolean puedeRecibir() {
        return puedeRecibir;
    }
}
