package es.safareyes.sb_school_events1_nuevo.servicios.impl;

import es.safareyes.sb_school_events1_nuevo.dtos.request.ReqPublicacionDTO;
import es.safareyes.sb_school_events1_nuevo.dtos.response.ResPublicacionDTO;
import es.safareyes.sb_school_events1_nuevo.exception.AccesoDenegadoException;
import es.safareyes.sb_school_events1_nuevo.exception.RecursoNoEncontradoException;
import es.safareyes.sb_school_events1_nuevo.exception.ReglaNegocioException;
import es.safareyes.sb_school_events1_nuevo.mappers.PublicacionMapper;
import es.safareyes.sb_school_events1_nuevo.modelos.Evento;
import es.safareyes.sb_school_events1_nuevo.modelos.Publicacion;
import es.safareyes.sb_school_events1_nuevo.modelos.Usuario;
import es.safareyes.sb_school_events1_nuevo.repositorios.IEvento;
import es.safareyes.sb_school_events1_nuevo.repositorios.IInscripcion;
import es.safareyes.sb_school_events1_nuevo.repositorios.IPublicacion;
import es.safareyes.sb_school_events1_nuevo.repositorios.IUsuario;
import es.safareyes.sb_school_events1_nuevo.servicios.IPublicacionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PublicacionServiceImpl implements IPublicacionService {

    private final IPublicacion publicacionRepository;
    private final IEvento eventoRepository;
    private final IUsuario usuarioRepository;
    private final IInscripcion inscripcionRepository;
    private final PublicacionMapper publicacionMapper;

    public PublicacionServiceImpl(IPublicacion publicacionRepository,
                                  IEvento eventoRepository,
                                  IUsuario usuarioRepository,
                                  IInscripcion inscripcionRepository,
                                  PublicacionMapper publicacionMapper) {
        this.publicacionRepository = publicacionRepository;
        this.eventoRepository = eventoRepository;
        this.usuarioRepository = usuarioRepository;
        this.inscripcionRepository = inscripcionRepository;
        this.publicacionMapper = publicacionMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResPublicacionDTO> obtenerTodas() {
        List<Publicacion> publicaciones = publicacionRepository.findAll();
        return publicacionMapper.aResponseList(publicaciones);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResPublicacionDTO> obtenerPorEvento(Integer eventoId) {
        List<Publicacion> publicaciones = publicacionRepository.findByEvento_Id(eventoId);
        return publicacionMapper.aResponseList(publicaciones);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResPublicacionDTO> obtenerPorUsuario(Integer usuarioId) {
        List<Publicacion> publicaciones = publicacionRepository.findByUsuario_Id(usuarioId);
        return publicacionMapper.aResponseList(publicaciones);
    }

    @Override
    @Transactional(readOnly = true)
    public ResPublicacionDTO obtenerPorId(Integer id) {
        Publicacion publicacion = publicacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Publicación no encontrada con ID: " + id));
        return publicacionMapper.aResponse(publicacion);
    }


    //-RN-09-//
    //-------//
    //Solo se publican resultados en eventos FINALIZADO ,
    // por su organizador o por estudiantes con asistencia confirmada.
    // Una publicación tiene texto de 1 a 2.000 caracteres y hasta 10 fotos.
    @Override
    @Transactional
    public ResPublicacionDTO crearPublicacion(Integer eventoId, Integer usuarioId, ReqPublicacionDTO dto) {
        Evento evento = eventoRepository.findById(eventoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Evento no encontrado con ID: " + eventoId));

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado con ID: " + usuarioId));

        if (!"FINALIZADO".equalsIgnoreCase(evento.estado)) {
            throw new ReglaNegocioException("Solo se pueden publicar resultados en eventos FINALIZADO");
        }

        boolean esOrganizador = false;
        if (evento.creador != null) {
            Integer creadorId = (evento.creador instanceof org.hibernate.proxy.HibernateProxy proxy)
                    ? (Integer) proxy.getHibernateLazyInitializer().getIdentifier()
                    : evento.creador.id;
            esOrganizador = java.util.Objects.equals(creadorId, usuarioId);
        }

        boolean esAsistenteConfirmado = inscripcionRepository.findByUsuario_IdAndEvento_Id(usuarioId, eventoId)
                .map(i -> Boolean.TRUE.equals(i.asistio))
                .orElse(false);

        if (!esOrganizador && !esAsistenteConfirmado) {
            throw new AccesoDenegadoException("Solo el organizador o asistentes confirmados pueden publicar resultados");
        }

        Publicacion publicacion = publicacionMapper.aEntidad(dto);
        publicacion.evento = evento;
        publicacion.usuario = usuario;
        publicacion.fecha = Timestamp.valueOf(LocalDateTime.now());

        Publicacion guardada = publicacionRepository.save(publicacion);
        return publicacionMapper.aResponse(guardada);
    }

    @Override
    @Transactional
    public ResPublicacionDTO actualizarPublicacion(Integer id, ReqPublicacionDTO dto, Integer usuarioId) {
        Publicacion publicacion = publicacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Publicación no encontrada con ID: " + id));

        if (!publicacion.usuario.id.equals(usuarioId)) {
            throw new AccesoDenegadoException("No tienes permisos para editar esta publicación");
        }

        publicacionMapper.actualizarEntidad(publicacion, dto);
        Publicacion actualizada = publicacionRepository.save(publicacion);
        return publicacionMapper.aResponse(actualizada);
    }

    @Override
    @Transactional
    public void eliminarPublicacion(Integer id, Integer usuarioId) {
        Publicacion publicacion = publicacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Publicación no encontrada con ID: " + id));

        if (!publicacion.usuario.id.equals(usuarioId)) {
            throw new AccesoDenegadoException("No tienes permisos para eliminar esta publicación");
        }

        publicacionRepository.delete(publicacion);
    }
}