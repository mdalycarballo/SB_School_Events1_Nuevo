package es.safareyes.sb_school_events1_nuevo.servicios.impl;

import es.safareyes.sb_school_events1_nuevo.modelos.Evento;
import es.safareyes.sb_school_events1_nuevo.modelos.Inscripcion;
import es.safareyes.sb_school_events1_nuevo.modelos.Notificacion;
import es.safareyes.sb_school_events1_nuevo.modelos.Usuario;
import es.safareyes.sb_school_events1_nuevo.repositorios.IEvento;
import es.safareyes.sb_school_events1_nuevo.repositorios.IInscripcion;
import es.safareyes.sb_school_events1_nuevo.repositorios.INotificacion;
import es.safareyes.sb_school_events1_nuevo.repositorios.IUsuario;
import es.safareyes.sb_school_events1_nuevo.dtos.request.ReqInscripcionDTO;
import es.safareyes.sb_school_events1_nuevo.dtos.response.ResInscripcionDTO;
import es.safareyes.sb_school_events1_nuevo.mappers.InscripcionMapper;
import es.safareyes.sb_school_events1_nuevo.servicios.IInscripcionService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class InscripcionServiceImpl implements IInscripcionService {

    private final IInscripcion inscripcionRepository;
    private final IEvento eventoRepository;
    private final IUsuario usuarioRepository;
    private final INotificacion notificacionRepository;
    private final InscripcionMapper inscripcionMapper;

    public InscripcionServiceImpl(IInscripcion inscripcionRepository,
                                  IEvento eventoRepository,
                                  IUsuario usuarioRepository,
                                  INotificacion notificacionRepository,
                                  InscripcionMapper inscripcionMapper) {
        this.inscripcionRepository = inscripcionRepository;
        this.eventoRepository = eventoRepository;
        this.usuarioRepository = usuarioRepository;
        this.notificacionRepository = notificacionRepository;
        this.inscripcionMapper = inscripcionMapper;
    }

    @Override
    @Transactional
    public ResInscripcionDTO inscribirse(ReqInscripcionDTO dto, Integer usuarioId) {
        Integer eventoId = dto.eventoId().intValue();

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        Evento evento = eventoRepository.findById(eventoId)
                .orElseThrow(() -> new RuntimeException("Evento no encontrado"));

        // Validar si ya está inscrito
        if (inscripcionRepository.findByUsuario_IdAndEvento_Id(usuarioId, eventoId).isPresent()) {
            throw new RuntimeException("El usuario ya está inscrito en este evento");
        }

        // Validar aforo máximo solo si el tipo es ASISTIRE
        if ("ASISTIRE".equalsIgnoreCase(dto.tipo()) && evento.aforoMaximo != null) {
            long confirmados = inscripcionRepository.countByEvento_IdAndEstado(eventoId, "CONFIRMADA");
            if (confirmados >= evento.aforoMaximo) {
                throw new RuntimeException("El aforo máximo para este evento ha sido alcanzado");
            }
        }

        Inscripcion inscripcion = new Inscripcion();
        inscripcion.usuario = usuario;
        inscripcion.evento = evento;
        inscripcion.tipo = dto.tipo();
        inscripcion.estado = "CONFIRMADA";
        inscripcion.asistio = false;
        inscripcion.fechaInscripcion = Timestamp.valueOf(LocalDateTime.now());

        Inscripcion guardada = inscripcionRepository.save(inscripcion);
        return inscripcionMapper.aResponse(guardada);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResInscripcionDTO> obtenerPorUsuario(Integer usuarioId) {
        List<Inscripcion> inscripciones = inscripcionRepository.findByUsuario_Id(usuarioId);
        return inscripcionMapper.aResponseList(inscripciones);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResInscripcionDTO> obtenerPorEvento(Integer eventoId) {
        List<Inscripcion> inscripciones = inscripcionRepository.findByEvento_Id(eventoId);
        return inscripcionMapper.aResponseList(inscripciones);
    }

    @Override
    @Transactional
    public ResInscripcionDTO cambiarEstado(Integer id, String nuevoEstado) {
        Inscripcion inscripcion = inscripcionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Inscripción no encontrada"));
        inscripcion.estado = nuevoEstado;
        return inscripcionMapper.aResponse(inscripcionRepository.save(inscripcion));
    }
    //-RN-07-//
    //-------//
    //Recordatorios a quienes tienen plaza: 24 horas y 1 hora antes del inicio, cada uno una sola vez.
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void enviarRecordatoriosEventos() {
        LocalDateTime ahora = LocalDateTime.now();
        List<Evento> eventos = eventoRepository.findAll();

        for (Evento evento : eventos) {
            if (!"PUBLICADO".equalsIgnoreCase(evento.estado) || evento.fechaInicio == null) {
                continue;
            }

            LocalDateTime inicio = evento.fechaInicio.toLocalDateTime();
            if (!ahora.isBefore(inicio)) {
                continue;
            }

            long minutosRestantes = Duration.between(ahora, inicio).toMinutes();

            if (minutosRestantes <= 1440 && minutosRestantes > 60) {
                procesarRecordatorioUnico(
                        evento,
                        "RECORDATORIO_24H",
                        "Recordatorio: faltan menos de 24 horas para el evento '" + evento.titulo + "'."
                );
            } else if (minutosRestantes <= 60 && minutosRestantes > 0) {
                procesarRecordatorioUnico(
                        evento,
                        "RECORDATORIO_1H",
                        "Recordatorio: falta menos de 1 hora para el inicio del evento '" + evento.titulo + "'."
                );
            }
        }
    }

    private void procesarRecordatorioUnico(Evento evento, String tipoRecordatorio, String mensaje) {
        List<Inscripcion> inscritos = inscripcionRepository.findByEvento_Id(evento.id);
        List<Notificacion> notificacionesEvento = notificacionRepository.findByEvento_Id(evento.id);

        for (Inscripcion ins : inscritos) {
            boolean tienePlaza = "CONFIRMADA".equalsIgnoreCase(ins.estado)
                    && "ASISTIRE".equalsIgnoreCase(ins.tipo);

            if (!tienePlaza || ins.usuario == null) {
                continue;
            }

            boolean yaEnviado = notificacionesEvento.stream().anyMatch(n ->
                    n.usuario != null
                            && n.usuario.id.equals(ins.usuario.id)
                            && tipoRecordatorio.equalsIgnoreCase(n.tipo)
            );

            if (!yaEnviado) {
                Notificacion notif = new Notificacion();
                notif.usuario = ins.usuario;
                notif.evento = evento;
                notif.tipo = tipoRecordatorio;
                notif.mensaje = mensaje;
                notif.leida = false;
                notif.fecha = Timestamp.valueOf(LocalDateTime.now());
                notificacionRepository.save(notif);
            }
        }
    }

    //-RN-08-//
    //-------//
    //Solo el organizador del evento o un administrador pasa lista, y solo de inscripciones con plaza.
    @Override
    @Transactional
    public ResInscripcionDTO registrarAsistencia(Integer id, Boolean asistio, Integer usuarioId) {
        Inscripcion inscripcion = inscripcionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Inscripción no encontrada"));

        Usuario solicitante = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        Evento evento = inscripcion.evento;
        if (evento == null) {
            throw new RuntimeException("La inscripción no tiene un evento asociado");
        }

        boolean esAdmin = "ADMIN".equalsIgnoreCase(solicitante.tipo)
                || "ADMINISTRADOR".equalsIgnoreCase(solicitante.tipo);
        boolean esOrganizador = evento.creador != null && evento.creador.id.equals(solicitante.id);

        if (!esAdmin && !esOrganizador) {
            throw new RuntimeException("Solo el organizador del evento o un administrador puede pasar lista");
        }

        if ("BORRADOR".equalsIgnoreCase(evento.estado) || "CANCELADO".equalsIgnoreCase(evento.estado)) {
            throw new RuntimeException("No se puede registrar asistencia en un evento en estado " + evento.estado);
        }

        boolean tienePlaza = "CONFIRMADA".equalsIgnoreCase(inscripcion.estado)
                && "ASISTIRE".equalsIgnoreCase(inscripcion.tipo);

        if (!tienePlaza) {
            throw new RuntimeException("Solo se puede pasar lista de inscripciones con plaza confirmada");
        }

        inscripcion.asistio = asistio;
        return inscripcionMapper.aResponse(inscripcionRepository.save(inscripcion));
    }

    //-RN-03-//
    //-------//
    //Si un evento tiene cursos asignados, solo se inscriben estudiantes de
    // esos cursos: 403. Sin cursos, está abierto a todo el centro.
    private void validarRequisitosInscripcion(Integer usuarioId, Evento evento){
        if(!"PUBLICADO".equalsIgnoreCase(evento.estado)){
            throw new RuntimeException("No puedes incribirte a un evento que no este publicado");
        }
        if(evento.fechaInicio != null && !LocalDateTime.now().isBefore(evento.fechaInicio.toLocalDateTime())){
            throw new RuntimeException("No puedes inscribiirte porque el evento ha terminado o ya ha comenzado");
        }
        Optional<Inscripcion> existente = inscripcionRepository.findByUsuario_IdAndEvento_Id(usuarioId, evento.id);
        if (existente.isPresent() && !"CANCELADA".equalsIgnoreCase(existente.get().estado)) {
            throw new RuntimeException("El usuario ya tiene una inscripción activa en este evento");
        }
    }

    //-RN-04-//
    //-------//
    //No hay inscripciones en eventos cancelados, finalizados o pasada la fecha límite:
    //422. Una inscripción por persona y evento; cambiar de «me interesa» a «asistiré» actualiza la existente
    private String determinarEstadoInscripcion(String tipo, Evento evento){
        if("ASISTIRE".equalsIgnoreCase(tipo) && evento.aforoMaximo != null){
            long confirmados = inscripcionRepository.countByEvento_IdAndEstado(evento.id , "CONFIRMADA");
            if(confirmados >= evento.aforoMaximo){
                return "EN_ESPERA";
            }
        }
        return "CONFIRMADA";
    }


    @Override
    @Transactional
    public void cancelarInscripcion(Integer id, Integer usuarioId) {
        Inscripcion inscripcion = inscripcionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Inscripción no encontrada"));

        if (!inscripcion.usuario.id.equals(usuarioId)) {
            throw new RuntimeException("No tienes permisos para cancelar esta inscripción");
        }

        if ("CANCELADA".equalsIgnoreCase(inscripcion.estado)) {
            throw new RuntimeException("La inscripción ya se encuentra cancelada");
        }

        Evento evento = inscripcion.evento;
        if (evento != null && ("FINALIZADO".equalsIgnoreCase(evento.estado) || "CANCELADO".equalsIgnoreCase(evento.estado))) {
            throw new RuntimeException("No se puede cancelar la inscripción de un evento " + evento.estado);
        }

        boolean ocupabaPlaza = "CONFIRMADA".equalsIgnoreCase(inscripcion.estado)
                && "ASISTIRE".equalsIgnoreCase(inscripcion.tipo);

        inscripcion.estado = "CANCELADA";
        inscripcionRepository.save(inscripcion);

        if (ocupabaPlaza && evento != null) {
            promocionarSiguienteEnEspera(evento);
        }
    }


    //-RN-05-//
    //-------//
    //«Asistiré» ocupa plaza. Si el aforo está completo, la inscripción queda EN_ESPERA con su posición.
    // Al borrarse alguien con plaza, promociona automáticamente el primero de la lista y se le notifica.
    private void promocionarSiguienteEnEspera(Evento evento) {
        List<Inscripcion> inscripcionesEvento = inscripcionRepository.findByEvento_Id(evento.id);
        Optional<Inscripcion> siguienteEnEspera = inscripcionesEvento.stream()
                .filter(ins -> "EN_ESPERA".equalsIgnoreCase(ins.estado) && "ASISTIRE".equalsIgnoreCase(ins.tipo))
                .min(Comparator.comparing(ins -> ins.fechaInscripcion != null ? ins.fechaInscripcion : new Timestamp(0)));

        if (siguienteEnEspera.isPresent()) {
            Inscripcion promovida = siguienteEnEspera.get();
            promovida.estado = "CONFIRMADA";
            inscripcionRepository.save(promovida);

            Notificacion notif = new Notificacion();
            notif.usuario = promovida.usuario;
            notif.evento = evento;
            notif.tipo = "PLAZA_CONFIRMADA";
            notif.mensaje = "Se ha liberado una plaza y tu inscripción para el evento '" + evento.titulo + "' ha sido confirmada.";
            notif.leida = false;
            notif.fecha = Timestamp.valueOf(LocalDateTime.now());
            notificacionRepository.save(notif);
        }
    }
}