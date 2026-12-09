export type Language = 'en' | 'pt' | 'es';

export type ContentPage = 'platform' | 'solutions' | 'technology' | 'about' | 'demo';

export interface Topic {
  title: string;
  description: string;
}

interface PageContent {
  eyebrow: string;
  title: string;
  description: string;
  topics: readonly Topic[];
}

interface SiteContent {
  navigation: readonly [string, string, string, string, string];
  language: string;
  secure: string;
  demo: string;
  demoNote: string;
  eyebrow: string;
  headline: string;
  description: string;
  pillars: readonly Topic[];
  platformLink: string;
  footer: string;
  repository: string;
  skip: string;
  pages: Record<ContentPage, PageContent>;
}

export const navigationPaths = ['/', '/platform', '/solutions', '/technology', '/about'] as const;

export const content: Record<Language, SiteContent> = {
  en: {
    navigation: ['Home', 'Platform', 'Solutions', 'Technology', 'About'],
    language: 'Language',
    secure: 'Secure Workspace',
    demo: 'Explore Live Demo',
    demoNote: 'Isolated demo in development',
    eyebrow: 'EUROPEAN LOGISTICS SOFTWARE',
    headline: 'Intelligent transport and logistics management.',
    description:
      'An engineering project for integrated fleet management, transport operations, tracking and financial intelligence.',
    pillars: [
      { title: 'Fleet management', description: 'Vehicle management and operational control.' },
      { title: 'Tracking', description: 'Simulated real-time visibility, planned.' },
      { title: 'Financial management', description: 'Operational cost analysis, planned.' },
      { title: 'Security', description: 'Coordinated authentication and access control.' },
    ],
    platformLink: 'Discover the platform',
    footer: 'Software engineering portfolio. Fictional logistics operation.',
    repository: 'Source code',
    skip: 'Skip to content',
    pages: {
      platform: {
        eyebrow: 'THE PLATFORM',
        title: 'One platform. Connected operations.',
        description:
          'A modular logistics management system designed around a fictional European transport company.',
        topics: [
          {
            title: 'Fleet',
            description:
              'Vehicle management API implemented. Operational dashboard in development.',
          },
          {
            title: 'Dispatch',
            description: 'Driver assignments, routes and shipments are planned modules.',
          },
          {
            title: 'Tracking',
            description: 'Simulated vehicle positions and live notifications are planned.',
          },
          {
            title: 'Finance',
            description: 'Cost management and operational financial analysis are planned.',
          },
        ],
      },
      solutions: {
        eyebrow: 'OPERATIONAL SOLUTIONS',
        title: 'Designed for transport operations.',
        description:
          'Explore the operational problems addressed by the project and its planned capabilities.',
        topics: [
          {
            title: 'Fleet organization',
            description:
              'Manage vehicle records and availability through the implemented operations API.',
          },
          {
            title: 'Transport planning',
            description: 'Planned workflows connect vehicles, drivers, routes and shipments.',
          },
          {
            title: 'Operational visibility',
            description:
              'Planned simulated GPS provides route progress and operational notifications.',
          },
          {
            title: 'Financial intelligence',
            description: 'Planned analysis connects transport activity with operational costs.',
          },
        ],
      },
      technology: {
        eyebrow: 'SOFTWARE ENGINEERING',
        title: 'Engineering behind the platform.',
        description:
          'A typed frontend and modular Java backend, built with automated quality gates and explicit security boundaries.',
        topics: [
          {
            title: 'Java and Spring Boot',
            description: 'Identity and operations services behind an API gateway.',
          },
          {
            title: 'React and TypeScript',
            description: 'Strict typing, reusable components and automated frontend tests.',
          },
          {
            title: 'PostgreSQL and Docker',
            description: 'Service-specific persistence and containerized local infrastructure.',
          },
          {
            title: 'Authentication',
            description:
              'JWT access tokens, refresh rotation, CSRF protection and browser session coordination. Real browser HTTPS integration has been validated locally.',
          },
          {
            title: 'Automated verification',
            description:
              'Backend, component and Chromium regression suites validate development checkpoints.',
          },
          {
            title: 'Architecture roadmap',
            description:
              'Kafka, simulated GPS streaming, Kubernetes and observability are planned.',
          },
        ],
      },
      about: {
        eyebrow: 'ABOUT THE PROJECT',
        title: 'Software engineering in motion.',
        description:
          'WJ Logistics is a software engineering portfolio project inspired by European road transport, with an initial focus on Spain.',
        topics: [
          {
            title: 'Purpose',
            description:
              'Demonstrate the design and implementation of an integrated logistics management system.',
          },
          {
            title: 'Fictional operation',
            description:
              'The company, branding and operational scenarios are fictional. This is not a commercial transport provider.',
          },
          {
            title: 'Open development',
            description:
              'The project is developed in stages, with documented architecture and automated verification.',
          },
        ],
      },
      demo: {
        eyebrow: 'PRODUCT DEMONSTRATION',
        title: 'Explore the logistics experience.',
        description:
          'The isolated visitor environment is still in development. No public administrative credentials or shared operational accounts are provided.',
        topics: [
          {
            title: 'No registration',
            description:
              'The planned demonstration will not require visitors to create an account.',
          },
          {
            title: 'Isolated environment',
            description: 'Visitor operations will be separated from private administrative data.',
          },
          {
            title: 'Simulated operations',
            description: 'The planned experience will use fictional fleet and transport scenarios.',
          },
        ],
      },
    },
  },
  pt: {
    navigation: ['Início', 'Plataforma', 'Soluções', 'Tecnologia', 'Sobre'],
    language: 'Idioma',
    secure: 'Área Segura',
    demo: 'Explorar Demonstração',
    demoNote: 'Demonstração isolada em desenvolvimento',
    eyebrow: 'SOFTWARE DE LOGÍSTICA EUROPEIA',
    headline: 'Gestão inteligente de transporte e logística.',
    description:
      'Um projeto de engenharia de software para gestão integrada de frota, operações de transporte, rastreamento e inteligência financeira.',
    pillars: [
      { title: 'Gestão de Frota', description: 'Gestão de veículos e controle operacional.' },
      { title: 'Rastreamento', description: 'Visibilidade simulada em tempo real, planejada.' },
      { title: 'Gestão Financeira', description: 'Análise de custos operacionais, planejada.' },
      { title: 'Segurança', description: 'Autenticação coordenada e controle de acesso.' },
    ],
    platformLink: 'Conheça a plataforma',
    footer: 'Portfólio de engenharia de software. Operação logística fictícia.',
    repository: 'Código-fonte',
    skip: 'Ir para o conteúdo',
    pages: {
      platform: {
        eyebrow: 'A PLATAFORMA',
        title: 'Uma plataforma. Operações conectadas.',
        description:
          'Um sistema modular de gestão logística desenvolvido em torno de uma transportadora europeia fictícia.',
        topics: [
          {
            title: 'Frota',
            description:
              'API de gestão de veículos implementada. Dashboard operacional em desenvolvimento.',
          },
          {
            title: 'Despacho',
            description: 'Motoristas, rotas e remessas são módulos planejados.',
          },
          {
            title: 'Rastreamento',
            description:
              'Posições simuladas de veículos e notificações em tempo real estão planejadas.',
          },
          {
            title: 'Finanças',
            description: 'Gestão de custos e análise financeira operacional estão planejadas.',
          },
        ],
      },
      solutions: {
        eyebrow: 'SOLUÇÕES OPERACIONAIS',
        title: 'Desenvolvido para operações de transporte.',
        description:
          'Conheça os problemas operacionais abordados pelo projeto e suas funcionalidades planejadas.',
        topics: [
          {
            title: 'Organização da frota',
            description:
              'Gerenciamento de registros e disponibilidade dos veículos pela API de operações implementada.',
          },
          {
            title: 'Planejamento de transporte',
            description: 'Fluxos planejados conectam veículos, motoristas, rotas e remessas.',
          },
          {
            title: 'Visibilidade operacional',
            description: 'GPS simulado planejado para acompanhar rotas e emitir notificações.',
          },
          {
            title: 'Inteligência financeira',
            description:
              'Análises planejadas relacionam atividades de transporte e custos operacionais.',
          },
        ],
      },
      technology: {
        eyebrow: 'ENGENHARIA DE SOFTWARE',
        title: 'A engenharia por trás da plataforma.',
        description:
          'Frontend tipado e backend modular em Java, com validações automatizadas e limites explícitos de segurança.',
        topics: [
          {
            title: 'Java e Spring Boot',
            description: 'Serviços de identidade e operações por trás de um API Gateway.',
          },
          {
            title: 'React e TypeScript',
            description: 'Tipagem estrita, componentes reutilizáveis e testes automatizados.',
          },
          {
            title: 'PostgreSQL e Docker',
            description: 'Persistência separada por serviço e infraestrutura local em containers.',
          },
          {
            title: 'Autenticação',
            description:
              'JWT, rotação de refresh tokens, proteção CSRF e coordenação de sessões. A integração HTTPS real no navegador foi validada localmente.',
          },
          {
            title: 'Verificação automatizada',
            description: 'Testes de backend, componentes e Chromium validam os checkpoints.',
          },
          {
            title: 'Roadmap de arquitetura',
            description:
              'Kafka, fluxo de GPS simulado, Kubernetes e observabilidade estão planejados.',
          },
        ],
      },
      about: {
        eyebrow: 'SOBRE O PROJETO',
        title: 'Engenharia de software em movimento.',
        description:
          'WJ Logistics é um projeto de portfólio de engenharia de software inspirado no transporte rodoviário europeu, com foco inicial na Espanha.',
        topics: [
          {
            title: 'Propósito',
            description:
              'Demonstrar o desenvolvimento de um sistema integrado de gestão logística.',
          },
          {
            title: 'Operação fictícia',
            description:
              'A empresa, identidade visual e cenários são fictícios. Não se trata de uma transportadora comercial.',
          },
          {
            title: 'Desenvolvimento aberto',
            description:
              'Projeto desenvolvido em etapas, com arquitetura documentada e verificações automatizadas.',
          },
        ],
      },
      demo: {
        eyebrow: 'DEMONSTRAÇÃO DO PRODUTO',
        title: 'Explore a experiência logística.',
        description:
          'O ambiente isolado para visitantes está em desenvolvimento. Não disponibilizamos credenciais administrativas públicas ou contas operacionais compartilhadas.',
        topics: [
          {
            title: 'Sem cadastro',
            description: 'A demonstração planejada não exigirá criação de conta.',
          },
          {
            title: 'Ambiente isolado',
            description:
              'Operações de visitantes serão separadas dos dados administrativos privados.',
          },
          {
            title: 'Operações simuladas',
            description:
              'A experiência planejada utilizará cenários fictícios de frota e transporte.',
          },
        ],
      },
    },
  },
  es: {
    navigation: ['Inicio', 'Plataforma', 'Soluciones', 'Tecnología', 'Acerca de'],
    language: 'Idioma',
    secure: 'Área segura',
    demo: 'Explorar demostración',
    demoNote: 'Demostración aislada en desarrollo',
    eyebrow: 'SOFTWARE DE LOGÍSTICA EUROPEA',
    headline: 'Gestión inteligente del transporte y la logística.',
    description:
      'Un proyecto de ingeniería de software para la gestión integrada de flotas, operaciones de transporte, seguimiento e inteligencia financiera.',
    pillars: [
      { title: 'Gestión de flotas', description: 'Gestión de vehículos y control operativo.' },
      { title: 'Seguimiento', description: 'Visibilidad simulada en tiempo real, prevista.' },
      { title: 'Gestión financiera', description: 'Análisis de costes operativos, previsto.' },
      { title: 'Seguridad', description: 'Autenticación coordinada y control de acceso.' },
    ],
    platformLink: 'Descubre la plataforma',
    footer: 'Portafolio de ingeniería de software. Operación logística ficticia.',
    repository: 'Código fuente',
    skip: 'Ir al contenido',
    pages: {
      platform: {
        eyebrow: 'LA PLATAFORMA',
        title: 'Una plataforma. Operaciones conectadas.',
        description:
          'Un sistema modular de gestión logística desarrollado en torno a una empresa europea de transporte ficticia.',
        topics: [
          {
            title: 'Flota',
            description: 'API de gestión de vehículos implementada. Panel operativo en desarrollo.',
          },
          { title: 'Despacho', description: 'Conductores, rutas y envíos son módulos previstos.' },
          {
            title: 'Seguimiento',
            description:
              'Posiciones simuladas de vehículos y notificaciones en tiempo real previstas.',
          },
          {
            title: 'Finanzas',
            description: 'Gestión de costes y análisis financiero operativo previstos.',
          },
        ],
      },
      solutions: {
        eyebrow: 'SOLUCIONES OPERATIVAS',
        title: 'Diseñado para operaciones de transporte.',
        description:
          'Conoce los problemas operativos abordados por el proyecto y sus funcionalidades previstas.',
        topics: [
          {
            title: 'Organización de flotas',
            description:
              'Gestión de registros y disponibilidad de vehículos mediante la API de operaciones implementada.',
          },
          {
            title: 'Planificación del transporte',
            description: 'Flujos previstos conectan vehículos, conductores, rutas y envíos.',
          },
          {
            title: 'Visibilidad operativa',
            description: 'GPS simulado previsto para seguir rutas y emitir notificaciones.',
          },
          {
            title: 'Inteligencia financiera',
            description:
              'Análisis previstos relacionan actividades de transporte y costes operativos.',
          },
        ],
      },
      technology: {
        eyebrow: 'INGENIERÍA DE SOFTWARE',
        title: 'La ingeniería detrás de la plataforma.',
        description:
          'Frontend tipado y backend modular en Java, con verificaciones automatizadas y límites de seguridad explícitos.',
        topics: [
          {
            title: 'Java y Spring Boot',
            description: 'Servicios de identidad y operaciones detrás de una puerta de enlace API.',
          },
          {
            title: 'React y TypeScript',
            description: 'Tipado estricto, componentes reutilizables y pruebas automatizadas.',
          },
          {
            title: 'PostgreSQL y Docker',
            description:
              'Persistencia independiente por servicio e infraestructura local en contenedores.',
          },
          {
            title: 'Autenticación',
            description:
              'JWT, rotación de tokens de renovación, protección CSRF y coordinación de sesiones. La integración HTTPS real en navegador ha sido validada localmente.',
          },
          {
            title: 'Verificación automatizada',
            description:
              'Pruebas de backend, componentes y Chromium validan los puntos de control.',
          },
          {
            title: 'Hoja de ruta',
            description:
              'Kafka, flujo de GPS simulado, Kubernetes y observabilidad están previstos.',
          },
        ],
      },
      about: {
        eyebrow: 'ACERCA DEL PROYECTO',
        title: 'Ingeniería de software en movimiento.',
        description:
          'WJ Logistics es un proyecto de portafolio de ingeniería de software inspirado en el transporte europeo por carretera, con enfoque inicial en España.',
        topics: [
          {
            title: 'Propósito',
            description: 'Demostrar el desarrollo de un sistema integrado de gestión logística.',
          },
          {
            title: 'Operación ficticia',
            description:
              'La empresa, identidad visual y escenarios son ficticios. No es un proveedor comercial de transporte.',
          },
          {
            title: 'Desarrollo abierto',
            description:
              'Proyecto desarrollado por etapas, con arquitectura documentada y verificaciones automatizadas.',
          },
        ],
      },
      demo: {
        eyebrow: 'DEMOSTRACIÓN DEL PRODUCTO',
        title: 'Explora la experiencia logística.',
        description:
          'El entorno aislado para visitantes está en desarrollo. No se proporcionan credenciales administrativas públicas ni cuentas operativas compartidas.',
        topics: [
          {
            title: 'Sin registro',
            description: 'La demostración prevista no requerirá crear una cuenta.',
          },
          {
            title: 'Entorno aislado',
            description:
              'Las operaciones de visitantes estarán separadas de los datos administrativos privados.',
          },
          {
            title: 'Operaciones simuladas',
            description:
              'La experiencia prevista utilizará escenarios ficticios de flota y transporte.',
          },
        ],
      },
    },
  },
};

export const editorial: Record<Language, Record<Exclude<ContentPage, 'demo'>, string>> = {
  en: {
    platform:
      'Transport management depends on a consistent view of vehicles, responsibilities and operational information. WJ Logistics is designed to bring these elements together through a modular system, connecting the implemented fleet API with future dispatch, tracking and financial workflows. Each capability is developed and verified independently before being integrated into the operational workspace.',
    solutions:
      'From vehicle availability to the completion of a shipment, transport operations require coordination across multiple stages. The project explores how structured records, controlled assignments and simulated route monitoring can support better operational decisions. Future financial modules will connect transport activity with the costs involved in keeping a fleet on the road.',
    technology:
      'The architecture separates identity management from operational services, with an API gateway controlling access to backend capabilities. Strict TypeScript contracts, automated regression tests and isolated persistence provide a foundation for controlled evolution. Event-driven tracking, distributed infrastructure and observability will extend this architecture in subsequent development stages.',
    about:
      'WJ Logistics is an independent software engineering portfolio inspired by European road transport. Its purpose is to demonstrate how a complex operational product can evolve from domain modelling and secure APIs into an integrated user experience. The company and photography are illustrative, while the source code, architecture and automated verification represent the actual development work.',
  },
  pt: {
    platform:
      'A gestão de transporte depende de uma visão consistente dos veículos, das responsabilidades e das informações operacionais. A WJ Logistics foi projetada para integrar esses elementos em um sistema modular, conectando a API de frota implementada aos futuros fluxos de despacho, rastreamento e gestão financeira. Cada capacidade é desenvolvida e validada individualmente antes de integrar o ambiente operacional.',
    solutions:
      'Da disponibilidade dos veículos à conclusão de uma entrega, as operações de transporte exigem coordenação entre diferentes etapas. O projeto explora como registros estruturados, atribuições controladas e monitoramento simulado de rotas podem apoiar melhores decisões operacionais. Os futuros módulos financeiros relacionarão as atividades de transporte aos custos envolvidos na manutenção de uma frota em movimento.',
    technology:
      'A arquitetura separa a gestão de identidade dos serviços operacionais, utilizando um API Gateway para controlar o acesso às capacidades do backend. Contratos TypeScript estritos, testes automatizados e persistência isolada sustentam uma evolução controlada. Rastreamento orientado a eventos, infraestrutura distribuída e observabilidade ampliarão essa arquitetura nas próximas etapas.',
    about:
      'A WJ Logistics é um projeto independente de portfólio de engenharia de software, inspirado no transporte rodoviário europeu. Seu propósito é demonstrar como um produto operacional complexo pode evoluir da modelagem de domínio e de APIs seguras até uma experiência integrada. A empresa e as fotografias são ilustrativas, enquanto o código-fonte, a arquitetura e as verificações automatizadas representam o trabalho real de desenvolvimento.',
  },
  es: {
    platform:
      'La gestión del transporte requiere una visión coherente de los vehículos, las responsabilidades y la información operativa. WJ Logistics está diseñada para integrar estos elementos en un sistema modular, conectando la API de flotas implementada con futuros flujos de despacho, seguimiento y gestión financiera. Cada capacidad se desarrolla y verifica de manera independiente antes de integrarse en el entorno operativo.',
    solutions:
      'Desde la disponibilidad de los vehículos hasta la finalización de una entrega, las operaciones de transporte requieren coordinación entre distintas etapas. El proyecto explora cómo los registros estructurados, las asignaciones controladas y el seguimiento simulado de rutas pueden apoyar mejores decisiones operativas. Los futuros módulos financieros relacionarán las actividades de transporte con los costes de mantener una flota en movimiento.',
    technology:
      'La arquitectura separa la gestión de identidad de los servicios operativos, utilizando una puerta de enlace API para controlar el acceso al backend. Los contratos estrictos de TypeScript, las pruebas automatizadas y la persistencia aislada permiten una evolución controlada. El seguimiento orientado a eventos, la infraestructura distribuida y la observabilidad ampliarán esta arquitectura en las siguientes etapas.',
    about:
      'WJ Logistics es un proyecto independiente de portafolio de ingeniería de software inspirado en el transporte europeo por carretera. Su propósito es demostrar cómo un producto operativo complejo puede evolucionar desde el modelado de dominio y las API seguras hasta una experiencia integrada. La empresa y las fotografías son ilustrativas, mientras que el código fuente, la arquitectura y las verificaciones automatizadas representan el trabajo real de desarrollo.',
  },
};
