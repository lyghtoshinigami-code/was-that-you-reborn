#version 150
uniform sampler2D DiffuseSampler;
in vec2 texCoord;
out vec4 fragColor;
void main(){
    vec4 c=texture(DiffuseSampler,texCoord);
    float y=dot(c.rgb,vec3(.2126,.7152,.0722));
    fragColor=vec4(mix(c.rgb,vec3(y),.72)*.72,c.a);
}
