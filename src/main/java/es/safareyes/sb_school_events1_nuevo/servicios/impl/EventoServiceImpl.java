package es.safareyes.sb_school_events1_nuevo.servicios.impl;

import es.safareyes.sb_school_events1_nuevo.modelos.Cambio_evento;
import es.safareyes.sb_school_events1_nuevo.modelos.Categoria;
import es.safareyes.sb_school_events1_nuevo.modelos.Evento;
import es.safareyes.sb_school_events1_nuevo.modelos.Inscripcion;
import es.safareyes.sb_school_events1_nuevo.modelos.Lugar;
import es.safareyes.sb_school_events1_nuevo.modelos.Notificacion;
import es.safareyes.sb_school_events1_nuevo.modelos.Usuario;
import es.safareyes.sb_school_events1_nuevo.repositorios.ICambio_evento;
import es.safareyes.sb_school_events1_nuevo.repositorios.ICategoria;
import es.safareyes.sb_school_events1_nuevo.repositorios.IEvento;
import es.safareyes.sb_school_events1_nuevo.repositorios.IInscripcion;
import es.safareyes.sb_school_events1_nuevo.repositorios.ILugar;
import es.safareyes.sb_school_events1_nuevo.repositorios.INotificacion;
import es.safareyes.sb_school_events1_nuevo.repositorios.IUsuario;
import es.safareyes.sb_school_events1_nuevo.dtos.request.ReqEventoDTO;
import es.safareyes.sb_school_events1_nuevo.dtos.response.ResEventoResumenDTO;
import es.safareyes.sb_school_events1_nuevo.mappers.EventoMapper;
import es.safareyes.sb_school_events1_nuevo.servicios.IEventoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class EventoServiceImpl implements IEventoService {

    private final IEvento eventoRepository;
    private final IUsuario usuarioRepository;
    private final ICategoria categoriaRepository;
    private final ILugar lugarRepository;
    private final ICambio_evento cambioEventoRepository;
    private final INotificacion notificacionRepository;
    private final IInscripcion inscripcionRepository;
    private final EventoMapper eventoMapper;

    public EventoServiceImpl(IEvento eventoRepository,
                             IUsuario usuarioRepository,
                             ICategoria categoriaRepository,
                             ILugar lugarRepository,
                             ICambio_evento cambioEventoRepository,
                             INotificacion notificacionRepository,
                             IInscripcion inscripcionRepository,
                             EventoMapper eventoMapper) {
        this.eventoRepository = eventoRepository;
        this.usuarioRepository = usuarioRepository;
        this.categoriaRepository = categoriaRepository;
        this.lugarRepository = lugarRepository;
        this.cambioEventoRepository = cambioEventoRepository;
        this.notificacionRepository = notificacionRepository;
        this.inscripcionRepository = inscripcionRepository;
        this.eventoMapper = eventoMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResEventoResumenDTO> obtenerTodos() {
        List<Evento> eventos = eventoRepository.findAll();
        return eventos.stream()
                .map(eventoMapper::aResumenDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResEventoResumenDTO> obtenerPorEstado(String estado) {
        List<Evento> eventos = eventoRepository.findByEstado(estado);
        return eventos.stream()
                .map(eventoMapper::aResumenDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ResEventoResumenDTO obtenerPorId(Integer id) {
        Evento evento = eventoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Evento no encontrado con ID: " + id));
        return eventoMapper.aResumenDTO(evento);
    }

    @Override
    @Transactional
    public ResEventoResumenDTO crearEvento(ReqEventoDTO dto, Integer creadorId) {
        Usuario creador = usuarioRepository.findById(creadorId)
                .orElseThrow(() -> new RuntimeException("Usuario creador no encontrado"));

        Categoria categoria = categoriaRepository.findById(dto.categoriaId().intValue())
                .orElseThrow(() -> new RuntimeException("Categoría no encontrada"));

        Lugar lugar = lugarRepository.findById(dto.lugarId().intValue())
                .orElseThrow(() -> new RuntimeException("Lugar no encontrado"));

        ValidarDatosEvento(dto, lugar, null);

        Evento evento = eventoMapper.aEntidad(dto);
        evento.creador = creador;
        evento.categoria = categoria;
        evento.lugar = lugar;
        evento.estado = "BORRADOR";

        Evento guardado = eventoRepository.save(evento);
        return eventoMapper.aResumenDTO(guardado);
    }

    @Override
    @Transactional
    public ResEventoResumenDTO actualizarEvento(Integer id, ReqEventoDTO dto) {
        Evento evento = eventoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Evento no encontrado con ID: " + id));

        validarModificacionEvento(evento, dto);

        Categoria categoria = categoriaRepository.findById(dto.categoriaId().intValue())
                .orElseThrow(() -> new RuntimeException("Categoría no encontrada"));

        Lugar lugar = lugarRepository.findById(dto.lugarId().intValue())
                .orElseThrow(() -> new RuntimeException("Lugar no encontrado"));

        ValidarDatosEvento(dto, lugar, evento.id);

        Timestamp inicioAnterior = evento.fechaInicio;
        Timestamp finAnterior = evento.fechaFin;
        Lugar lugarAnterior = evento.lugar;
        boolean estabaPublicado = "PUBLICADO".equalsIgnoreCase(evento.estado);

        eventoMapper.actualizarEntidad(evento, dto);
        evento.categoria = categoria;
        evento.lugar = lugar;

        Evento actualizado = eventoRepository.save(evento);

        if (estabaPublicado) {
            registrarYNotificarCambios(actualizado, inicioAnterior, finAnterior, lugarAnterior);
        }

        return eventoMapper.aResumenDTO(actualizado);
    }


    //-RN-02-//
    //-------//
    //BORRADOR → PUBLICADO → FINALIZADO y BORRADOR | PUBLICADO → CANCELADO . Los estudiantes
    //solo ven eventos PUBLICADO y FINALIZADO .
    @Override
    @Transactional
    public void cambiarEstado(Integer id, String nuevoEstado) {
        Evento evento = eventoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Evento no encontrado"));

        validarTransicionEstado(evento.estado, nuevoEstado);

        evento.estado = nuevoEstado.toUpperCase();
        eventoRepository.save(evento);

        if ("CANCELADO".equalsIgnoreCase(nuevoEstado)) {
            notificarInscritos(evento, "EVENTO_CANCELADO", "El evento '" + evento.titulo + "' ha sido cancelado.");
        }
    }

    private void validarTransicionEstado(String estadoActual, String nuevoEstado) {
        if (nuevoEstado == null || nuevoEstado.isBlank()) {
            throw new RuntimeException("El nuevo estado no puede estar vacío");
        }

        String actual = estadoActual != null ? estadoActual.toUpperCase() : "";
        String destino = nuevoEstado.toUpperCase();

        if (actual.equals(destino)) {
            throw new RuntimeException("El evento ya se encuentra en estado " + actual);
        }

        boolean transicionValida = switch (actual) {
            case "BORRADOR" -> destino.equals("PUBLICADO") || destino.equals("CANCELADO");
            case "PUBLICADO" -> destino.equals("FINALIZADO") || destino.equals("CANCELADO");
            case "FINALIZADO", "CANCELADO" -> false;
            default -> false;
        };

        if (!transicionValida) {
            throw new RuntimeException("Transición de estado no permitida: de " + actual + " a " + destino);
        }
    }


    @Override
    @Transactional
    public void eliminarEvento(Integer id) {
        Evento evento = eventoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Evento no encontrado"));

        validarEliminacionEvento(evento);

        eventoRepository.delete(evento);
    }

    //-RN-10-//
    //-------//
    //Los informes de participación solo cuentan asistencia confirmada en eventos FINALIZADO .
    @Override
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> obtenerInformeParticipacion(Integer eventoId) {
        Evento evento = eventoRepository.findById(eventoId)
                .orElseThrow(() -> new RuntimeException("Evento no encontrado con ID: " + eventoId));

        if (!"FINALIZADO".equalsIgnoreCase(evento.estado)) {
            throw new RuntimeException("Los informes de participación solo se generan para eventos FINALIZADO");
        }

        List<Inscripcion> inscripciones = inscripcionRepository.findByEvento_Id(eventoId);

        long totalInscritos = inscripciones.stream()
                .filter(i -> !"CANCELADA".equalsIgnoreCase(i.estado))
                .count();

        long asistenciaConfirmada = inscripciones.stream()
                .filter(i -> "ASISTIRE".equalsIgnoreCase(i.tipo)
                        && "CONFIRMADA".equalsIgnoreCase(i.estado)
                        && Boolean.TRUE.equals(i.asistio))
                .count();

        java.util.Map<String, Object> informe = new java.util.LinkedHashMap<>();
        informe.put("eventoId", evento.id);
        informe.put("titulo", evento.titulo);
        informe.put("estado", evento.estado);
        informe.put("totalInscritos", totalInscritos);
        informe.put("asistenciaConfirmada", asistenciaConfirmada);
        return informe;
    }

    private void validarModificacionEvento(Evento evento, ReqEventoDTO dto) {
        if ("FINALIZADO".equalsIgnoreCase(evento.estado) || "CANCELADO".equalsIgnoreCase(evento.estado)) {
            throw new RuntimeException("No se puede modificar un evento en estado " + evento.estado);
        }

        long inscritosActivos = contarInscripcionesActivas(evento.id);
        if (inscritosActivos > 0 && dto.aforoMaximo() != null && dto.aforoMaximo() < inscritosActivos) {
            throw new RuntimeException("No se puede reducir el aforo máximo por debajo de los inscritos actuales (" + inscritosActivos + ")");
        }
    }

    private void validarEliminacionEvento(Evento evento) {
        if ("FINALIZADO".equalsIgnoreCase(evento.estado) || "CANCELADO".equalsIgnoreCase(evento.estado)) {
            throw new RuntimeException("No se puede eliminar un evento en estado " + evento.estado);
        }

        long inscritosActivos = contarInscripcionesActivas(evento.id);
        if (inscritosActivos > 0) {
            throw new RuntimeException("No se puede eliminar el evento porque tiene " + inscritosActivos + " inscripciones activas. Debe cancelarlo en su lugar.");
        }
    }

    private long contarInscripcionesActivas(Integer eventoId) {
        return inscripcionRepository.findByEvento_Id(eventoId).stream()
                .filter(ins -> !"CANCELADA".equalsIgnoreCase(ins.estado))
                .count();
    }



    private void registrarYNotificarCambios(Evento evento, Timestamp inicioAnt, Timestamp finAnt, Lugar lugarAnt) {
        boolean huboCambiosCriticos = false;

        if (!Objects.equals(inicioAnt, evento.fechaInicio)) {
            guardarHistorialCambio(evento, "fecha_inicio", String.valueOf(inicioAnt), String.valueOf(evento.fechaInicio));
            huboCambiosCriticos = true;
        }
        if (!Objects.equals(finAnt, evento.fechaFin)) {
            guardarHistorialCambio(evento, "fecha_fin", String.valueOf(finAnt), String.valueOf(evento.fechaFin));
            huboCambiosCriticos = true;
        }
        if (lugarAnt != null && evento.lugar != null && !Objects.equals(lugarAnt.id, evento.lugar.id)) {
            guardarHistorialCambio(evento, "lugar", lugarAnt.nombre, evento.lugar.nombre);
            huboCambiosCriticos = true;
        }

        if (huboCambiosCriticos) {
            notificarInscritos(evento, "CAMBIO_EVENTO", "Se han modificado la fecha o el lugar del evento '" + evento.titulo + "'.");
        }
    }

    //-RN-06-//
    //-------//
    //Cambiar inicio, fin o lugar de un evento publicado guarda el cambio en un historial
    // (campo, valor anterior, valor nuevo, fecha, autor) y notifica a todos los inscritos.
    // Cancelar también notifica.
    private void guardarHistorialCambio(Evento evento, String campo, String valorAnterior, String valorNuevo) {
        Cambio_evento cambio = new Cambio_evento();
        cambio.evento = evento;
        String nombreAutor = evento.creador != null ? evento.creador.nombre : "Sistema";
        cambio.cambios = "Campo: " + campo + " | Anterior: " + valorAnterior + " | Nuevo: " + valorNuevo + " | Autor: " + nombreAutor;
        cambio.fecha = Timestamp.valueOf(LocalDateTime.now());
        cambioEventoRepository.save(cambio);
    }

    //-RN-01-//
    //-------//
    //Fin posterior al inicio; fecha límite de inscripción anterior o igual al inicio;
    // el aforo del evento no supera el del lugar.
    // No puede haber dos eventos no cancelados que se solapen en el mismo lugar: 409
    private void ValidarDatosEvento(ReqEventoDTO dto, Lugar lugar, Integer eventoIdExcluir){
        if(dto.inicio() == null || dto.fin() == null){
            throw new RuntimeException("Las fechas son obligatoraias");
        }
        if(!dto.fin().isAfter(dto.inicio())){
            throw new RuntimeException("La fecha de inicio no puede estar despues de la fecha final");
        }
        if(dto.aforoMaximo() == null || dto.aforoMaximo() <= 0){
            throw new RuntimeException("el aforo maximo no puede ser 0");
        }
        List<Evento> eventosEnLugar = eventoRepository.findByLugar_Id(lugar.id);
        for (Evento existente : eventosEnLugar) {
            if (eventoIdExcluir != null && Objects.equals(existente.id, eventoIdExcluir)) {
                continue;
            }
            if ("CANCELADO".equalsIgnoreCase(existente.estado)) {
                continue;
            }
            if (existente.fechaInicio != null && existente.fechaFin != null) {
                boolean haySolapamiento = dto.inicio().isBefore(existente.fechaFin.toLocalDateTime())
                        && dto.fin().isAfter(existente.fechaInicio.toLocalDateTime());
                if (haySolapamiento) {
                    throw new RuntimeException("El lugar '" + lugar.nombre + "' ya está ocupado en esa franja horaria por el evento '" + existente.titulo + "'");
                }
            }
        }
    }

    private void notificarInscritos(Evento evento, String tipo, String mensaje) {
        List<Inscripcion> inscripciones = inscripcionRepository.findByEvento_Id(evento.id);
        for (Inscripcion ins : inscripciones) {
            if (!"CANCELADA".equalsIgnoreCase(ins.estado)) {
                Notificacion notif = new Notificacion();
                notif.usuario = ins.usuario;
                notif.evento = evento;
                notif.tipo = tipo;
                notif.mensaje = mensaje;
                notif.leida = false;
                notif.fecha = Timestamp.valueOf(LocalDateTime.now());
                notificacionRepository.save(notif);
            }
        }
    }
}