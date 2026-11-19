#include "GLVideoRendererYUV420Filter.h"
#include "GLShaders.h"

GLVideoRendererYUV420Filter::GLVideoRendererYUV420Filter() {
    m_fragmentShader.push_back(kFragmentShader);
    m_fragmentShader.push_back(kFragmentShader1);
    m_fragmentShader.push_back(kFragmentShader2);
    m_fragmentShader.push_back(kFragmentShader3);
    m_fragmentShader.push_back(kFragmentShader4);
    m_fragmentShader.push_back(kFragmentShader5);
    m_fragmentShader.push_back(kFragmentShader6);
    m_fragmentShader.push_back(kFragmentShader7);
    m_fragmentShader.push_back(kFragmentShader8);
    m_fragmentShader.push_back(kFragmentShader9);
    m_fragmentShader.push_back(kFragmentShader10);
    m_fragmentShader.push_back(kFragmentShader11);
    m_fragmentShader.push_back(kFragmentShader12);

    m_programs.assign(m_fragmentShader.size(), 0);
}

GLVideoRendererYUV420Filter::~GLVideoRendererYUV420Filter() {
    deletePrograms();
}

void GLVideoRendererYUV420Filter::init(ANativeWindow *window, AAssetManager *assetManager,
                                       size_t width, size_t height) {
    deletePrograms();
    GLVideoRendererYUV420::init(window, assetManager, width, height);
}

void GLVideoRendererYUV420Filter::deletePrograms() {
    for (auto &program: m_programs) {
        if (program == m_program) m_program = 0;
        delete_program(program);
    }
}

void GLVideoRendererYUV420Filter::setParameters(uint32_t params) {
    GLVideoRendererYUV420::setParameters(params);
    m_filter = params & 0x0000000F;
}

uint32_t GLVideoRendererYUV420Filter::getParameters() {
    // Called from the UI thread, so only report the immutable filter count.
    return (m_fragmentShader.size() << 4) & 0x000000F0;
}

void GLVideoRendererYUV420Filter::render() {
    if (m_filter < m_fragmentShader.size() && (m_filter != m_prevFilter || !m_program)) {
        m_prevFilter = m_filter;

        // Fall back to the cached default filter so the base class never creates
        // a program that m_programs doesn't own.
        GLuint program = getProgram(m_filter);
        if (!program) program = getProgram(0);
        if (program) {
            setProgram(program);
        }
    }

    GLVideoRendererYUV420::render();
}

GLuint GLVideoRendererYUV420Filter::getProgram(size_t filter) {
    GLuint &program = m_programs[filter];
    if (!program) {
        program = create_program(kVertexShader, m_fragmentShader[filter], m_vertexShader,
                                 m_pixelShader);
    }
    return program;
}
