-- =====================================================================
-- Proyecto MANANI - Empresa Fenix (Quilpue, Chile)
-- Esquema fisico de la base de datos en Supabase (PostgreSQL 15)
-- Fase 2 - Sprint 3 | Equipo: Marcia Alvarez (PO), Nicolas Pimentel (SM/Dev),
-- Matias Rosales (Dev, Sprint 1)
--
-- Este script reconstruye el esquema utilizado por la aplicacion Android.
-- Los nombres de columnas entre comillas dobles conservan la nomenclatura
-- historica del negocio (por ejemplo "Nombre_cliente"), porque PostgREST
-- los expone tal cual a la app Kotlin.
--
-- Orden de ejecucion: 1) extensiones, 2) tablas de catalogo, 3) tablas de
-- medida, 4) tablas transaccionales, 5) indices, 6) RLS, 7) datos semilla.
-- =====================================================================

-- 1) Extensiones -------------------------------------------------------
create extension if not exists "pgcrypto";

-- 2) Tablas de catalogo ------------------------------------------------
create table if not exists public.tipo_pedido (
    id          serial primary key,
    nombre      text not null unique,
    descripcion text
);
comment on table public.tipo_pedido is
    'Catalogo de prendas que se pueden confeccionar en un pedido.';

create table if not exists public.personas (
    id               bigserial primary key,
    nombre_completo  text not null,
    created_at       timestamptz not null default now()
);
comment on table public.personas is
    'Personas asociadas a un pedido (un pedido puede vestir a varias personas).';

-- 3) Tablas de medidas -------------------------------------------------
create table if not exists public.pantalon (
    id          bigserial primary key,
    ancho       numeric(6,2),
    alto        numeric(6,2),
    alto_talle  numeric(6,2),
    cintura     numeric(6,2),
    cadera      numeric(6,2),
    tiro        numeric(6,2)
);
comment on table public.pantalon is
    'Medidas en centimetros de un pantalon o buzo (parte inferior).';

create table if not exists public.polera (
    id           bigserial primary key,
    espalda      numeric(6,2),
    ancho        numeric(6,2),
    alto         numeric(6,2),
    cisa         numeric(6,2),
    alto_talle   numeric(6,2),
    largo_manga  numeric(6,2),
    cintura      numeric(6,2),
    cadera       numeric(6,2),
    tiro         numeric(6,2)
);
comment on table public.polera is
    'Medidas en centimetros de una polera, poleron o chaqueta.';

create table if not exists public.birrete_estola (
    id       bigserial primary key,
    birrete  numeric(6,2),
    estola   numeric(6,2)
);
comment on table public.birrete_estola is
    'Medidas de birrete y estola para pedidos de licenciatura.';

-- 4) Tablas transaccionales -------------------------------------------
create table if not exists public.pedidos (
    id                  bigserial primary key,
    "Nombre_cliente"    text not null,
    "Material_utilizado" text,
    "Detalle"           text,
    "Monto"             integer check ("Monto" is null or "Monto" >= 0),
    "Estado"            text not null default 'pendiente'
                        check ("Estado" in ('pendiente', 'en_proceso', 'entregado')),
    "Fecha"             date,
    "Colegio"           text,
    created_at          timestamptz not null default now()
);
comment on table public.pedidos is
    'Pedido de confeccion: cliente, monto, estado, fecha de entrega y colegio.';

create table if not exists public.detalle_pedidos (
    id                 bigserial primary key,
    id_pedido          bigint not null references public.pedidos(id) on delete cascade,
    id_persona         bigint references public.personas(id) on delete set null,
    nombre_completo    text,
    tipo_pedido_id     integer references public.tipo_pedido(id) on delete set null,
    pantalon_id        bigint references public.pantalon(id) on delete set null,
    polera_id          bigint references public.polera(id) on delete set null,
    birrete_estola_id  bigint references public.birrete_estola(id) on delete set null,
    "Espalda"          numeric(6,2),
    ancho              numeric(6,2),
    "Alto"             numeric(6,2),
    cisa               numeric(6,2),
    alto_talle         numeric(6,2),
    largo_manga        numeric(6,2),
    "Cintura"          numeric(6,2),
    "Cadera"           numeric(6,2),
    "Tiro"             numeric(6,2),
    "Ancho_pierna"     numeric(6,2),
    "Ancho_pierna_int" numeric(6,2),
    "Alto_falda"       numeric(6,2),
    "Alto_pantalon"    numeric(6,2),
    "Birrete"          numeric(6,2)
);
comment on table public.detalle_pedidos is
    'Detalle por persona y prenda de un pedido. Guarda las medidas
     desnormalizadas para conservar el historico aunque cambie el catalogo.';

create table if not exists public.inventario (
    id              bigserial primary key,
    nombre_material text not null,
    "Tipo_m"        text,
    "Cantidad_m"    integer check ("Cantidad_m" is null or "Cantidad_m" >= 0),
    "Unidad_medida" text default 'mts',
    "costo_m"       bigint check ("costo_m" is null or "costo_m" >= 0),
    "imagen_m"      text not null default '',
    created_at      timestamptz not null default now(),
    updated_at      timestamptz not null default now()
);
comment on table public.inventario is
    'Stock actual de telas e insumos. costo_m se expresa en pesos chilenos
     por unidad de medida e imagen_m guarda la ruta en el bucket materiales.';

create table if not exists public.historial_inventario (
    id              bigserial primary key,
    id_material     bigint references public.inventario(id) on delete cascade,
    nombre_material text not null,
    fecha           date not null default current_date,
    cantidad        integer not null default 0,
    unidad_medida   text,
    costo           bigint
);
comment on table public.historial_inventario is
    'Compras o reposiciones de stock. Es la serie historica que alimenta
     el dashboard de costos y el motor predictivo (HU-14).';

create table if not exists public.materiales_pedido (
    id              bigserial primary key,
    id_pedido       bigint not null references public.pedidos(id) on delete cascade,
    id_material     bigint references public.inventario(id) on delete set null,
    nombre_material text not null,
    cantidad        numeric(10,2),
    unidad_medida   text,
    fecha           date not null default current_date
);
comment on table public.materiales_pedido is
    'Materiales consumidos por pedido. Al crear el pedido se descuenta el
     stock en inventario y se registra el consumo para la prediccion.';

-- 5) Indices -----------------------------------------------------------
create index if not exists idx_pedidos_fecha        on public.pedidos ("Fecha");
create index if not exists idx_pedidos_estado       on public.pedidos ("Estado");
create index if not exists idx_detalle_pedido       on public.detalle_pedidos (id_pedido);
create index if not exists idx_detalle_persona      on public.detalle_pedidos (id_persona);
create index if not exists idx_materiales_pedido    on public.materiales_pedido (id_pedido);
create index if not exists idx_materiales_material  on public.materiales_pedido (id_material);
create index if not exists idx_materiales_fecha     on public.materiales_pedido (fecha);
create index if not exists idx_historial_material   on public.historial_inventario (id_material);
create index if not exists idx_historial_fecha      on public.historial_inventario (fecha);
create index if not exists idx_inventario_nombre    on public.inventario (nombre_material);

-- 6) Seguridad a nivel de fila (RLS) -----------------------------------
-- La aplicacion usa Supabase Auth: el token JWT identifica al usuario y
-- PostgREST aplica estas politicas. Sin sesion no se puede leer ni escribir.
alter table public.pedidos             enable row level security;
alter table public.detalle_pedidos     enable row level security;
alter table public.personas            enable row level security;
alter table public.tipo_pedido         enable row level security;
alter table public.pantalon            enable row level security;
alter table public.polera              enable row level security;
alter table public.birrete_estola      enable row level security;
alter table public.inventario          enable row level security;
alter table public.historial_inventario enable row level security;
alter table public.materiales_pedido   enable row level security;

do $$
declare
    t text;
begin
    foreach t in array array[
        'pedidos', 'detalle_pedidos', 'personas', 'tipo_pedido', 'pantalon',
        'polera', 'birrete_estola', 'inventario', 'historial_inventario',
        'materiales_pedido'
    ]
    loop
        execute format(
            'drop policy if exists "acceso_autenticado" on public.%I', t);
        execute format(
            'create policy "acceso_autenticado" on public.%I
                for all
                to authenticated
                using (auth.uid() is not null)
                with check (auth.uid() is not null)', t);
    end loop;
end $$;

-- 7) Datos semilla del catalogo ---------------------------------------
insert into public.tipo_pedido (nombre, descripcion) values
    ('Polera',                    'Polera de algodon o pique'),
    ('Polera educacion fisica',   'Polera de educacion fisica'),
    ('Pantalon',                  'Pantalon de uniforme'),
    ('Buzo',                      'Buzo completo o superior'),
    ('Falda',                     'Falda de uniforme'),
    ('Delantal',                  'Delantal escolar'),
    ('Poleron',                   'Poleron de uniforme'),
    ('Chaqueta',                  'Chaqueta de uniforme'),
    ('Birrete y estola',          'Implementos de licenciatura')
on conflict (nombre) do nothing;

-- 8) Buckets de Storage ------------------------------------------------
-- Las imagenes de inventario se guardan en el bucket "materiales".
-- Se crea desde el panel de Supabase (Storage > New bucket) con acceso
-- publico de lectura y escritura restringida a usuarios autenticados.
