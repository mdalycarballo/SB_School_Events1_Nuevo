package es.safareyes.sb_school_events1_nuevo.config;

import es.safareyes.sb_school_events1_nuevo.controladores.*;
import es.safareyes.sb_school_events1_nuevo.mappers.*;
import es.safareyes.sb_school_events1_nuevo.modelos.*;
import es.safareyes.sb_school_events1_nuevo.repositorios.*;
import es.safareyes.sb_school_events1_nuevo.servicios.impl.*;
import jakarta.persistence.EntityManager;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

@Configuration
@Import({
        // Seguridad
        SecurityConfig.class,

        // Controladores
        ErrorGlobalController.class,
        EventoController.class,
        InscripcionController.class,
        PublicacionController.class,
        UsuarioController.class,

        // Servicios
        EventoServiceImpl.class,
        InscripcionServiceImpl.class,
        PublicacionServiceImpl.class,
        UsuarioServiceImpl.class,

        // Mappers generados por MapStruct
        CategoriaMapperImpl.class,
        CursoMapperImpl.class,
        EventoMapperImpl.class,
        InscripcionMapperImpl.class,
        LugarMapperImpl.class,
        PublicacionMapperImpl.class,
        UsuarioMapperImpl.class
})
public class AppConfig {

    @Bean
    public EntityManagerFactoryBuilderCustomizer entityManagerFactoryBuilderCustomizer() {
        return builder -> builder.setPersistenceUnitPostProcessors(pui -> {
            pui.addManagedClassName(Cambio_evento.class.getName());
            pui.addManagedClassName(Categoria.class.getName());
            pui.addManagedClassName(Curso.class.getName());
            pui.addManagedClassName(Evento.class.getName());
            pui.addManagedClassName(Evento_curso.class.getName());
            pui.addManagedClassName(Evento_requisito.class.getName());
            pui.addManagedClassName(Foto_publicacion.class.getName());
            pui.addManagedClassName(Inscripcion.class.getName());
            pui.addManagedClassName(Lugar.class.getName());
            pui.addManagedClassName(Notificacion.class.getName());
            pui.addManagedClassName(Publicacion.class.getName());
            pui.addManagedClassName(Requisitos.class.getName());
            pui.addManagedClassName(Usuario.class.getName());
        });
    }

    @Bean
    public JpaRepositoryFactory jpaRepositoryFactory(EntityManager entityManager) {
        return new JpaRepositoryFactory(entityManager);
    }

    @Bean public ICambio_evento cambioEventoRepo(JpaRepositoryFactory f) { return f.getRepository(ICambio_evento.class); }
    @Bean public ICategoria categoriaRepo(JpaRepositoryFactory f) { return f.getRepository(ICategoria.class); }
    @Bean public ICurso cursoRepo(JpaRepositoryFactory f) { return f.getRepository(ICurso.class); }
    @Bean public IEvento eventoRepo(JpaRepositoryFactory f) { return f.getRepository(IEvento.class); }
    @Bean public IEvento_curso eventoCursoRepo(JpaRepositoryFactory f) { return f.getRepository(IEvento_curso.class); }
    @Bean public IEvento_requisito eventoRequisitoRepo(JpaRepositoryFactory f) { return f.getRepository(IEvento_requisito.class); }
    @Bean public IFoto_publicacion fotoPublicacionRepo(JpaRepositoryFactory f) { return f.getRepository(IFoto_publicacion.class); }
    @Bean public IInscripcion inscripcionRepo(JpaRepositoryFactory f) { return f.getRepository(IInscripcion.class); }
    @Bean public ILugar lugarRepo(JpaRepositoryFactory f) { return f.getRepository(ILugar.class); }
    @Bean public INotificacion notificacionRepo(JpaRepositoryFactory f) { return f.getRepository(INotificacion.class); }
    @Bean public IPublicacion publicacionRepo(JpaRepositoryFactory f) { return f.getRepository(IPublicacion.class); }
    @Bean public IRequisitos requisitosRepo(JpaRepositoryFactory f) { return f.getRepository(IRequisitos.class); }
    @Bean public IUsuario usuarioRepo(JpaRepositoryFactory f) { return f.getRepository(IUsuario.class); }
}