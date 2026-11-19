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
}

GLVideoRendererYUV420Filter::~GLVideoRendererYUV420Filter() = default;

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

        isProgramChanged = true;
        delete_program(m_program);
        createProgram(kVertexShader, m_fragmentShader.at(m_filter));
    }

    GLVideoRendererYUV420::render();
}
