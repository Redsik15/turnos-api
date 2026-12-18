package io.github.redsik15.turnos.servicio;

import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.RecursoNoEncontradoException;
import io.github.redsik15.turnos.servicio.ServicioDtos.ServicioRequest;
import io.github.redsik15.turnos.servicio.ServicioDtos.ServicioResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicioService {

    private final ServicioRepository servicios;

    public ServicioService(ServicioRepository servicios) {
        this.servicios = servicios;
    }

    @Transactional(readOnly = true)
    public List<ServicioResponse> listar(boolean incluirInactivos) {
        List<Servicio> resultado = incluirInactivos
                ? servicios.findAllByOrderByNombreAsc()
                : servicios.findByActivoTrueOrderByNombreAsc();
        return resultado.stream().map(ServicioResponse::de).toList();
    }

    @Transactional(readOnly = true)
    public ServicioResponse obtener(Long id) {
        return ServicioResponse.de(buscar(id));
    }

    @Transactional
    public ServicioResponse crear(ServicioRequest request) {
        if (servicios.existsByNombreIgnoreCase(request.nombre().trim())) {
            throw new ConflictoException("Ya existe un servicio con ese nombre");
        }
        Servicio servicio = new Servicio(request.nombre(), request.descripcion(), request.duracionMinutos(),
                request.precio());
        if (Boolean.FALSE.equals(request.activo())) {
            servicio.desactivar();
        }
        return ServicioResponse.de(servicios.save(servicio));
    }

    @Transactional
    public ServicioResponse actualizar(Long id, ServicioRequest request) {
        Servicio servicio = buscar(id);
        if (servicios.existsByNombreIgnoreCaseAndIdNot(request.nombre().trim(), id)) {
            throw new ConflictoException("Ya existe un servicio con ese nombre");
        }
        servicio.actualizar(request.nombre(), request.descripcion(), request.duracionMinutos(), request.precio(),
                !Boolean.FALSE.equals(request.activo()));
        return ServicioResponse.de(servicio);
    }

    /**
     * Baja lógica: los turnos históricos siguen referenciando el servicio,
     * así que no se borra, solo deja de ofrecerse.
     */
    @Transactional
    public void desactivar(Long id) {
        buscar(id).desactivar();
    }

    @Transactional(readOnly = true)
    public Servicio buscar(Long id) {
        return servicios.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Servicio", id));
    }
}
