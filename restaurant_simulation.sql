--
-- PostgreSQL database dump
--

\restrict fZitwbrPbkAtY7jQXngsfqtEqUx1OuD6bfkL1j1j0BZhjaBHC6FddAkKytBjduD

-- Dumped from database version 18.3
-- Dumped by pg_dump version 18.3

-- Started on 2026-12-18 10:26:06

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- TOC entry 870 (class 1247 OID 18188)
-- Name: dish_status; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.dish_status AS ENUM (
    'WAITING',
    'COOKING',
    'DONE'
);


ALTER TYPE public.dish_status OWNER TO postgres;

--
-- TOC entry 867 (class 1247 OID 18178)
-- Name: session_status; Type: TYPE; Schema: public; Owner: postgres
--

CREATE TYPE public.session_status AS ENUM (
    'PREPARING',
    'RUNNING',
    'COMPLETED',
    'CANCELLED'
);


ALTER TYPE public.session_status OWNER TO postgres;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- TOC entry 226 (class 1259 OID 18244)
-- Name: dishes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.dishes (
    id bigint NOT NULL,
    session_id bigint NOT NULL,
    queue_position integer NOT NULL,
    name character varying(150) NOT NULL,
    cook_seconds integer NOT NULL,
    status public.dish_status DEFAULT 'WAITING'::public.dish_status NOT NULL,
    chef_id bigint,
    cooking_started_at timestamp with time zone,
    completed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT dishes_check CHECK ((((status = 'WAITING'::public.dish_status) AND (chef_id IS NULL) AND (cooking_started_at IS NULL) AND (completed_at IS NULL)) OR ((status = 'COOKING'::public.dish_status) AND (chef_id IS NOT NULL) AND (cooking_started_at IS NOT NULL) AND (completed_at IS NULL)) OR ((status = 'DONE'::public.dish_status) AND (chef_id IS NOT NULL) AND (cooking_started_at IS NOT NULL) AND (completed_at IS NOT NULL) AND (completed_at >= cooking_started_at)))),
    CONSTRAINT dishes_cook_seconds_check CHECK (((cook_seconds >= 1) AND (cook_seconds <= 5))),
    CONSTRAINT dishes_queue_position_check CHECK ((queue_position >= 1))
);


ALTER TABLE public.dishes OWNER TO postgres;

--
-- TOC entry 234 (class 1255 OID 18307)
-- Name: claim_next_dish(bigint, bigint); Type: FUNCTION; Schema: public; Owner: postgres
--

CREATE FUNCTION public.claim_next_dish(p_session_id bigint, p_chef_id bigint) RETURNS SETOF public.dishes
    LANGUAGE plpgsql
    AS $$
BEGIN
    -- Kiểm tra đầu bếp có thuộc phiên mô phỏng hay không.
    IF NOT EXISTS (
        SELECT 1
        FROM chefs
        WHERE session_id = p_session_id
          AND id = p_chef_id
    ) THEN
        RAISE EXCEPTION
            'Chef % does not belong to session %',
            p_chef_id,
            p_session_id;
    END IF;

    -- Khóa món tiếp theo để tránh nhiều worker lấy cùng một món.
    RETURN QUERY
    WITH next_dish AS (
        SELECT d.id
        FROM dishes AS d
        WHERE d.session_id = p_session_id
          AND d.status = 'WAITING'
        ORDER BY d.queue_position, d.id
        LIMIT 1
        FOR UPDATE OF d SKIP LOCKED
    )
    UPDATE dishes AS d
    SET
        status = 'COOKING',
        chef_id = p_chef_id,
        cooking_started_at = NOW()
    FROM next_dish
    WHERE d.id = next_dish.id
    RETURNING d.*;
END;
$$;


ALTER FUNCTION public.claim_next_dish(p_session_id bigint, p_chef_id bigint) OWNER TO postgres;

--
-- TOC entry 233 (class 1259 OID 18324)
-- Name: app_users; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.app_users (
    id bigint NOT NULL,
    username character varying(50) NOT NULL,
    password_hash character varying(100) NOT NULL,
    role character varying(20) DEFAULT 'USER'::character varying NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_app_users_role CHECK (((role)::text = ANY ((ARRAY['USER'::character varying, 'ADMIN'::character varying])::text[]))),
    CONSTRAINT chk_app_users_username CHECK (((username)::text ~ '^[a-z0-9._-]{3,50}$'::text))
);


ALTER TABLE public.app_users OWNER TO postgres;

--
-- TOC entry 232 (class 1259 OID 18323)
-- Name: app_users_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

ALTER TABLE public.app_users ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.app_users_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- TOC entry 224 (class 1259 OID 18226)
-- Name: chefs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.chefs (
    id bigint NOT NULL,
    session_id bigint NOT NULL,
    name character varying(100) NOT NULL
);


ALTER TABLE public.chefs OWNER TO postgres;

--
-- TOC entry 223 (class 1259 OID 18225)
-- Name: chefs_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

ALTER TABLE public.chefs ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.chefs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- TOC entry 220 (class 1259 OID 18196)
-- Name: comparison_groups; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.comparison_groups (
    id bigint NOT NULL,
    name character varying(150) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


ALTER TABLE public.comparison_groups OWNER TO postgres;

--
-- TOC entry 219 (class 1259 OID 18195)
-- Name: comparison_groups_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

ALTER TABLE public.comparison_groups ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.comparison_groups_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- TOC entry 228 (class 1259 OID 18278)
-- Name: cooking_logs; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.cooking_logs (
    id bigint NOT NULL,
    session_id bigint NOT NULL,
    dish_id bigint NOT NULL,
    chef_id bigint NOT NULL,
    chef_name_snapshot character varying(100) NOT NULL,
    dish_name_snapshot character varying(150) NOT NULL,
    started_at timestamp with time zone NOT NULL,
    ended_at timestamp with time zone NOT NULL,
    duration_seconds numeric(12,3) GENERATED ALWAYS AS (round(EXTRACT(epoch FROM (ended_at - started_at)), 3)) STORED,
    CONSTRAINT cooking_logs_check CHECK ((ended_at >= started_at))
);


ALTER TABLE public.cooking_logs OWNER TO postgres;

--
-- TOC entry 227 (class 1259 OID 18277)
-- Name: cooking_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

ALTER TABLE public.cooking_logs ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.cooking_logs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- TOC entry 225 (class 1259 OID 18243)
-- Name: dishes_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

ALTER TABLE public.dishes ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.dishes_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- TOC entry 222 (class 1259 OID 18206)
-- Name: simulation_sessions; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.simulation_sessions (
    id bigint NOT NULL,
    comparison_group_id bigint,
    name character varying(150),
    status public.session_status DEFAULT 'PREPARING'::public.session_status NOT NULL,
    chef_count integer DEFAULT 3 NOT NULL,
    started_at timestamp with time zone,
    ended_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT simulation_sessions_check CHECK (((ended_at IS NULL) OR (started_at IS NULL) OR (ended_at >= started_at))),
    CONSTRAINT simulation_sessions_chef_count_check CHECK ((chef_count >= 1))
);


ALTER TABLE public.simulation_sessions OWNER TO postgres;

--
-- TOC entry 221 (class 1259 OID 18205)
-- Name: simulation_sessions_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

ALTER TABLE public.simulation_sessions ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.simulation_sessions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- TOC entry 229 (class 1259 OID 18308)
-- Name: v_chef_stats; Type: VIEW; Schema: public; Owner: postgres
--

CREATE VIEW public.v_chef_stats AS
 SELECT c.session_id,
    c.id AS chef_id,
    c.name AS chef_name,
    (count(cl.id))::integer AS completed_dishes,
    (COALESCE(sum(cl.duration_seconds), (0)::numeric))::numeric(12,3) AS total_cook_seconds
   FROM (public.chefs c
     LEFT JOIN public.cooking_logs cl ON (((cl.session_id = c.session_id) AND (cl.chef_id = c.id))))
  GROUP BY c.session_id, c.id, c.name;


ALTER VIEW public.v_chef_stats OWNER TO postgres;

--
-- TOC entry 231 (class 1259 OID 18318)
-- Name: v_comparison_results; Type: VIEW; Schema: public; Owner: postgres
--

CREATE VIEW public.v_comparison_results AS
SELECT
    NULL::bigint AS comparison_group_id,
    NULL::bigint AS session_id,
    NULL::character varying(150) AS session_name,
    NULL::integer AS chef_count,
    NULL::public.session_status AS status,
    NULL::integer AS completed_dishes,
    NULL::numeric AS elapsed_seconds;


ALTER VIEW public.v_comparison_results OWNER TO postgres;

--
-- TOC entry 230 (class 1259 OID 18313)
-- Name: v_session_progress; Type: VIEW; Schema: public; Owner: postgres
--

CREATE VIEW public.v_session_progress AS
SELECT
    NULL::bigint AS session_id,
    NULL::character varying(150) AS session_name,
    NULL::public.session_status AS status,
    NULL::integer AS chef_count,
    NULL::integer AS total_dishes,
    NULL::integer AS waiting_dishes,
    NULL::integer AS cooking_dishes,
    NULL::integer AS completed_dishes,
    NULL::timestamp with time zone AS started_at,
    NULL::timestamp with time zone AS ended_at,
    NULL::numeric AS elapsed_seconds;


ALTER VIEW public.v_session_progress OWNER TO postgres;

--
-- TOC entry 5113 (class 0 OID 18324)
-- Dependencies: 233
-- Data for Name: app_users; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.app_users (id, username, password_hash, role, enabled, created_at) FROM stdin;
1	admin	$2a$10$YKbb.edRoUVr99GRsORhceOoXWnYlSoJXmaJeO4TKzGZt/dTTFSIu	USER	t	2026-12-18 10:21:11.386075+07
\.


--
-- TOC entry 5107 (class 0 OID 18226)
-- Dependencies: 224
-- Data for Name: chefs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.chefs (id, session_id, name) FROM stdin;
\.


--
-- TOC entry 5103 (class 0 OID 18196)
-- Dependencies: 220
-- Data for Name: comparison_groups; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.comparison_groups (id, name, created_at) FROM stdin;
\.


--
-- TOC entry 5111 (class 0 OID 18278)
-- Dependencies: 228
-- Data for Name: cooking_logs; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.cooking_logs (id, session_id, dish_id, chef_id, chef_name_snapshot, dish_name_snapshot, started_at, ended_at) FROM stdin;
\.


--
-- TOC entry 5109 (class 0 OID 18244)
-- Dependencies: 226
-- Data for Name: dishes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.dishes (id, session_id, queue_position, name, cook_seconds, status, chef_id, cooking_started_at, completed_at, created_at) FROM stdin;
\.


--
-- TOC entry 5105 (class 0 OID 18206)
-- Dependencies: 222
-- Data for Name: simulation_sessions; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.simulation_sessions (id, comparison_group_id, name, status, chef_count, started_at, ended_at, created_at) FROM stdin;
\.


--
-- TOC entry 5119 (class 0 OID 0)
-- Dependencies: 232
-- Name: app_users_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.app_users_id_seq', 1, true);


--
-- TOC entry 5120 (class 0 OID 0)
-- Dependencies: 223
-- Name: chefs_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.chefs_id_seq', 1, false);


--
-- TOC entry 5121 (class 0 OID 0)
-- Dependencies: 219
-- Name: comparison_groups_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.comparison_groups_id_seq', 1, false);


--
-- TOC entry 5122 (class 0 OID 0)
-- Dependencies: 227
-- Name: cooking_logs_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.cooking_logs_id_seq', 1, false);


--
-- TOC entry 5123 (class 0 OID 0)
-- Dependencies: 225
-- Name: dishes_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.dishes_id_seq', 1, false);


--
-- TOC entry 5124 (class 0 OID 0)
-- Dependencies: 221
-- Name: simulation_sessions_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.simulation_sessions_id_seq', 1, false);


--
-- TOC entry 4943 (class 2606 OID 18339)
-- Name: app_users app_users_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.app_users
    ADD CONSTRAINT app_users_pkey PRIMARY KEY (id);


--
-- TOC entry 4945 (class 2606 OID 18341)
-- Name: app_users app_users_username_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.app_users
    ADD CONSTRAINT app_users_username_key UNIQUE (username);


--
-- TOC entry 4923 (class 2606 OID 18233)
-- Name: chefs chefs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.chefs
    ADD CONSTRAINT chefs_pkey PRIMARY KEY (id);


--
-- TOC entry 4925 (class 2606 OID 18235)
-- Name: chefs chefs_session_id_id_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.chefs
    ADD CONSTRAINT chefs_session_id_id_key UNIQUE (session_id, id);


--
-- TOC entry 4927 (class 2606 OID 18237)
-- Name: chefs chefs_session_id_name_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.chefs
    ADD CONSTRAINT chefs_session_id_name_key UNIQUE (session_id, name);


--
-- TOC entry 4919 (class 2606 OID 18204)
-- Name: comparison_groups comparison_groups_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.comparison_groups
    ADD CONSTRAINT comparison_groups_pkey PRIMARY KEY (id);


--
-- TOC entry 4937 (class 2606 OID 18292)
-- Name: cooking_logs cooking_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cooking_logs
    ADD CONSTRAINT cooking_logs_pkey PRIMARY KEY (id);


--
-- TOC entry 4939 (class 2606 OID 18294)
-- Name: cooking_logs cooking_logs_session_id_dish_id_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cooking_logs
    ADD CONSTRAINT cooking_logs_session_id_dish_id_key UNIQUE (session_id, dish_id);


--
-- TOC entry 4929 (class 2606 OID 18260)
-- Name: dishes dishes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.dishes
    ADD CONSTRAINT dishes_pkey PRIMARY KEY (id);


--
-- TOC entry 4931 (class 2606 OID 18262)
-- Name: dishes dishes_session_id_id_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.dishes
    ADD CONSTRAINT dishes_session_id_id_key UNIQUE (session_id, id);


--
-- TOC entry 4933 (class 2606 OID 18264)
-- Name: dishes dishes_session_id_queue_position_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.dishes
    ADD CONSTRAINT dishes_session_id_queue_position_key UNIQUE (session_id, queue_position);


--
-- TOC entry 4921 (class 2606 OID 18219)
-- Name: simulation_sessions simulation_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.simulation_sessions
    ADD CONSTRAINT simulation_sessions_pkey PRIMARY KEY (id);


--
-- TOC entry 4940 (class 1259 OID 18306)
-- Name: idx_cooking_logs_chef; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cooking_logs_chef ON public.cooking_logs USING btree (session_id, chef_id);


--
-- TOC entry 4941 (class 1259 OID 18305)
-- Name: idx_cooking_logs_session; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_cooking_logs_session ON public.cooking_logs USING btree (session_id, started_at);


--
-- TOC entry 4934 (class 1259 OID 18276)
-- Name: idx_dishes_session_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_dishes_session_status ON public.dishes USING btree (session_id, status);


--
-- TOC entry 4935 (class 1259 OID 18275)
-- Name: uq_dishes_one_active_per_chef; Type: INDEX; Schema: public; Owner: postgres
--

CREATE UNIQUE INDEX uq_dishes_one_active_per_chef ON public.dishes USING btree (session_id, chef_id) WHERE (status = 'COOKING'::public.dish_status);


--
-- TOC entry 5101 (class 2618 OID 18321)
-- Name: v_comparison_results _RETURN; Type: RULE; Schema: public; Owner: postgres
--

CREATE OR REPLACE VIEW public.v_comparison_results AS
 SELECT s.comparison_group_id,
    s.id AS session_id,
    s.name AS session_name,
    s.chef_count,
    s.status,
    (count(d.id) FILTER (WHERE (d.status = 'DONE'::public.dish_status)))::integer AS completed_dishes,
        CASE
            WHEN ((s.started_at IS NOT NULL) AND (s.ended_at IS NOT NULL)) THEN round(EXTRACT(epoch FROM (s.ended_at - s.started_at)), 3)
            ELSE NULL::numeric
        END AS elapsed_seconds
   FROM (public.simulation_sessions s
     LEFT JOIN public.dishes d ON ((d.session_id = s.id)))
  WHERE (s.comparison_group_id IS NOT NULL)
  GROUP BY s.comparison_group_id, s.id;


--
-- TOC entry 5100 (class 2618 OID 18316)
-- Name: v_session_progress _RETURN; Type: RULE; Schema: public; Owner: postgres
--

CREATE OR REPLACE VIEW public.v_session_progress AS
 SELECT s.id AS session_id,
    s.name AS session_name,
    s.status,
    s.chef_count,
    (count(d.id))::integer AS total_dishes,
    (count(d.id) FILTER (WHERE (d.status = 'WAITING'::public.dish_status)))::integer AS waiting_dishes,
    (count(d.id) FILTER (WHERE (d.status = 'COOKING'::public.dish_status)))::integer AS cooking_dishes,
    (count(d.id) FILTER (WHERE (d.status = 'DONE'::public.dish_status)))::integer AS completed_dishes,
    s.started_at,
    s.ended_at,
        CASE
            WHEN ((s.started_at IS NOT NULL) AND (s.ended_at IS NOT NULL)) THEN round(EXTRACT(epoch FROM (s.ended_at - s.started_at)), 3)
            ELSE NULL::numeric
        END AS elapsed_seconds
   FROM (public.simulation_sessions s
     LEFT JOIN public.dishes d ON ((d.session_id = s.id)))
  GROUP BY s.id;


--
-- TOC entry 4947 (class 2606 OID 18238)
-- Name: chefs chefs_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.chefs
    ADD CONSTRAINT chefs_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.simulation_sessions(id) ON DELETE CASCADE;


--
-- TOC entry 4950 (class 2606 OID 18300)
-- Name: cooking_logs cooking_logs_session_id_chef_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cooking_logs
    ADD CONSTRAINT cooking_logs_session_id_chef_id_fkey FOREIGN KEY (session_id, chef_id) REFERENCES public.chefs(session_id, id);


--
-- TOC entry 4951 (class 2606 OID 18295)
-- Name: cooking_logs cooking_logs_session_id_dish_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.cooking_logs
    ADD CONSTRAINT cooking_logs_session_id_dish_id_fkey FOREIGN KEY (session_id, dish_id) REFERENCES public.dishes(session_id, id) ON DELETE CASCADE;


--
-- TOC entry 4948 (class 2606 OID 18270)
-- Name: dishes dishes_session_id_chef_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.dishes
    ADD CONSTRAINT dishes_session_id_chef_id_fkey FOREIGN KEY (session_id, chef_id) REFERENCES public.chefs(session_id, id);


--
-- TOC entry 4949 (class 2606 OID 18265)
-- Name: dishes dishes_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.dishes
    ADD CONSTRAINT dishes_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.simulation_sessions(id) ON DELETE CASCADE;


--
-- TOC entry 4946 (class 2606 OID 18220)
-- Name: simulation_sessions simulation_sessions_comparison_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.simulation_sessions
    ADD CONSTRAINT simulation_sessions_comparison_group_id_fkey FOREIGN KEY (comparison_group_id) REFERENCES public.comparison_groups(id) ON DELETE SET NULL;


-- Completed on 2026-12-18 10:26:06

--
-- PostgreSQL database dump complete
--

\unrestrict fZitwbrPbkAtY7jQXngsfqtEqUx1OuD6bfkL1j1j0BZhjaBHC6FddAkKytBjduD

CREATE TABLE IF NOT EXISTS public.payment_transactions (
    transaction_ref VARCHAR(64) PRIMARY KEY,
    amount_vnd BIGINT NOT NULL CHECK (amount_vnd > 0),
    vnp_transaction_no VARCHAR(100),
    table_id INTEGER,
    table_session_id VARCHAR(100),
    paid_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_payment_transactions_paid_at
    ON public.payment_transactions (paid_at);

