
-- Users
CREATE TABLE public.users (
    id BIGSERIAL NOT NULL,
    username VARCHAR(50) NOT NULL,
    email VARCHAR(254) NOT NULL,
    password_hash TEXT NOT NULL,
    "role" VARCHAR(20) DEFAULT 'reader' NOT NULL,
    created_at TIMESTAMPTZ DEFAULT now() NOT NULL,

    CONSTRAINT users_pkey PRIMARY KEY (id),
    CONSTRAINT users_username_key UNIQUE (username),
    CONSTRAINT users_email_key UNIQUE (email),
    CONSTRAINT chk_users_role
        CHECK ("role" IN ('reader', 'moderator'))
);


-- Manga
CREATE TABLE public.manga (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    title TEXT NOT NULL,
    description TEXT,

    CONSTRAINT manga_pkey PRIMARY KEY (id),
    CONSTRAINT uq_manga_title UNIQUE (title)
);


-- Chapters
CREATE TABLE public.chapters (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    manga_id BIGINT NOT NULL,
    chapter_number INTEGER NOT NULL,
    title TEXT NOT NULL,

    CONSTRAINT chapters_pkey PRIMARY KEY (id),
    CONSTRAINT uq_chapter_manga_num
        UNIQUE (manga_id, chapter_number),
    CONSTRAINT fk_manga_chapters
        FOREIGN KEY (manga_id)
        REFERENCES public.manga(id)
        ON DELETE CASCADE
);


-- Chapter pages
CREATE TABLE public.chapter_pages (
    chapter_id BIGINT NOT NULL,
    page_number INTEGER NOT NULL,
    storage_key TEXT NOT NULL,
    content_type TEXT NOT NULL,
    file_size BIGINT NOT NULL,

    CONSTRAINT chapter_pages_file_size_check
        CHECK (file_size >= 0),

    CONSTRAINT chapter_pages_page_number_check
        CHECK (page_number > 0),

    CONSTRAINT chapter_pages_pkey
        PRIMARY KEY (chapter_id, page_number),

    CONSTRAINT chapter_pages_storage_key_key
        UNIQUE (storage_key),

    CONSTRAINT chapter_pages_chapter_id_fkey
        FOREIGN KEY (chapter_id)
        REFERENCES public.chapters(id)
        ON DELETE CASCADE
);
